# Shared by the qa-*.ps1 scripts. Dot-source it; it does nothing by itself.
$ErrorActionPreference = "Stop"

# QA by default. Production sets MENTORA_SECRET_PREFIX in its terminal, such as mp-prod.
$SecretPrefix = if ($env:MENTORA_SECRET_PREFIX) { $env:MENTORA_SECRET_PREFIX } else { "mp-qa" }

# Names of the secrets of identity-service in Secrets Manager.
$SecretNames = @{
    SigningKey        = "$SecretPrefix/identity-service/signing-key"
    EmergencyKey      = "$SecretPrefix/identity-service/emergency-key"
    ProviderKey       = "$SecretPrefix/identity-service/provider-secrets-key"
    AppPassword       = "$SecretPrefix/identity-service/db-app-password"
    MigrationPassword = "$SecretPrefix/identity-service/db-migration-password"
    AdminPassword     = "$SecretPrefix/identity-service/first-administrator-password"
    Authorizer        = "$SecretPrefix/api-authorizer"
}

# Names of the secrets of tenant-service.
$TenantSecretNames = @{
    AppPassword       = "$SecretPrefix/tenant-service/db-app-password"
    MigrationPassword = "$SecretPrefix/tenant-service/db-migration-password"
}

# Names of the secrets of audit-service.
$AuditSecretNames = @{
    AppPassword       = "$SecretPrefix/audit-service/db-app-password"
    MigrationPassword = "$SecretPrefix/audit-service/db-migration-password"
    SigningKey        = "$SecretPrefix/audit-service/signing-key"
    PublicKey         = "$SecretPrefix/audit-service/signing-public-key"
}

# Names of the secrets of Keycloak.
$KeycloakSecretNames = @{
    DatabasePassword      = "$SecretPrefix/keycloak/db-password"
    ConsolePassword       = "$SecretPrefix/keycloak/console-password"
    ClientSecret          = "$SecretPrefix/keycloak/identity-client-secret"
    AdministratorPassword = "$SecretPrefix/keycloak/first-administrator-password"
}

function Assert-LastCommand([string]$What) {
    if ($LASTEXITCODE -ne 0) { throw "$What failed with exit code $LASTEXITCODE." }
}

function Get-SecretText([string]$Id) {
    $lines = aws secretsmanager get-secret-value --secret-id $Id --query SecretString --output text
    Assert-LastCommand "Reading the secret $Id"
    return ($lines -join "`n")
}

function New-RandomBytes([int]$Count) {
    $bytes = New-Object byte[] $Count
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    return $bytes
}

# Letters and digits only, so a password never needs quoting in SQL or in an address.
function New-Password {
    $alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
    return -join (New-RandomBytes 32 | ForEach-Object { $alphabet[$_ % $alphabet.Length] })
}

function Find-Secret([string]$Name) {
    $arn = aws secretsmanager list-secrets --filters "Key=name,Values=$Name" `
        --query "SecretList[?Name=='$Name'].ARN" --output text
    Assert-LastCommand "Listing secrets"
    return $arn
}

function Save-Secret([string]$Name, [string]$Value, [string]$ExistingArn) {
    $file = [IO.Path]::GetTempFileName()
    try {
        [IO.File]::WriteAllText($file, $Value)
        if ($ExistingArn) {
            aws secretsmanager put-secret-value --secret-id $ExistingArn --secret-string "file://$file" | Out-Null
            Assert-LastCommand "Updating the secret $Name"
            return $ExistingArn
        }
        $arn = aws secretsmanager create-secret --name $Name --secret-string "file://$file" --query ARN --output text
        Assert-LastCommand "Creating the secret $Name"
        return $arn
    } finally {
        Remove-Item $file
    }
}

function New-SecretIfMissing([string]$Name, [scriptblock]$Value) {
    $arn = Find-Secret $Name
    if ($arn) { return $arn }
    return Save-Secret $Name (& $Value) $null
}

function Read-TemporaryPassword([string]$Prompt, [int]$MinimumLength) {
    $typed = Read-Host $Prompt -AsSecureString
    $password = [Net.NetworkCredential]::new("", $typed).Password
    if ($password.Length -lt $MinimumLength -or $password -like "*adminmentorapredict*") {
        throw "Use $MinimumLength characters or more, without the user name."
    }
    return $password
}

# Forwards a local port to a private address through the bastion. Close it with Close-Tunnel.
function Open-Tunnel([string]$BastionInstanceId, [string]$RemoteHost, [int]$RemotePort, [int]$LocalPort) {
    $parameters = Join-Path $env:TEMP "mp-tunnel-$LocalPort.json"
    $json = @{ host = @($RemoteHost); portNumber = @("$RemotePort"); localPortNumber = @("$LocalPort") } |
        ConvertTo-Json -Compress
    [IO.File]::WriteAllText($parameters, $json)
    $process = Start-Process aws -PassThru -WindowStyle Hidden -ArgumentList @(
        "ssm", "start-session", "--target", $BastionInstanceId,
        "--document-name", "AWS-StartPortForwardingSessionToRemoteHost",
        "--parameters", "file://$parameters")
    foreach ($attempt in 1..30) {
        Start-Sleep -Seconds 1
        $client = New-Object Net.Sockets.TcpClient
        try {
            $client.Connect("127.0.0.1", $LocalPort)
            return $process
        } catch {
            if ($process.HasExited) { break }
        } finally {
            $client.Close()
        }
    }
    Close-Tunnel $process
    throw "The tunnel to ${RemoteHost}:$RemotePort did not open. Check the Session Manager plugin and the bastion."
}

function Close-Tunnel($Process) {
    # aws starts the Session Manager plugin as a child: end both.
    if ($Process -and -not $Process.HasExited) { taskkill /PID $Process.Id /T /F | Out-Null }
}

# Runs SQL with the psql of a container. The password travels in the environment, never as argument.
function Invoke-Psql([string]$User, [string]$Password, [int]$Port, [string]$Sql, [string]$Database = "idn") {
    $env:PGPASSWORD = $Password
    try {
        $result = $Sql | docker run --rm -i -e PGPASSWORD postgres:17-alpine psql -v ON_ERROR_STOP=1 -tA `
            "host=host.docker.internal port=$Port dbname=$Database user=$User sslmode=require"
        Assert-LastCommand "psql as $User"
        return $result
    } finally {
        Remove-Item Env:PGPASSWORD
    }
}
