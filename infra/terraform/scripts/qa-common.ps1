# Shared by the qa-*.ps1 scripts. Dot-source it; it does nothing by itself.
$ErrorActionPreference = "Stop"

# Names of the secrets of identity-service in Secrets Manager.
$SecretNames = @{
    SigningKey        = "mp-qa/identity-service/signing-key"
    EmergencyKey      = "mp-qa/identity-service/emergency-key"
    ProviderKey       = "mp-qa/identity-service/provider-secrets-key"
    AppPassword       = "mp-qa/identity-service/db-app-password"
    MigrationPassword = "mp-qa/identity-service/db-migration-password"
    AdminPassword     = "mp-qa/identity-service/first-administrator-password"
    Authorizer        = "mp-qa/api-authorizer"
}

function Assert-LastCommand([string]$What) {
    if ($LASTEXITCODE -ne 0) { throw "$What failed with exit code $LASTEXITCODE." }
}

function Get-SecretText([string]$Id) {
    $lines = aws secretsmanager get-secret-value --secret-id $Id --query SecretString --output text
    Assert-LastCommand "Reading the secret $Id"
    return ($lines -join "`n")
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
function Invoke-Psql([string]$User, [string]$Password, [int]$Port, [string]$Sql) {
    $env:PGPASSWORD = $Password
    try {
        $result = $Sql | docker run --rm -i -e PGPASSWORD postgres:17-alpine psql -v ON_ERROR_STOP=1 -tA `
            "host=host.docker.internal port=$Port dbname=identity user=$User sslmode=require"
        Assert-LastCommand "psql as $User"
        return $result
    } finally {
        Remove-Item Env:PGPASSWORD
    }
}
