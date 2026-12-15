# Read-only subject recovery; dot-source in the PowerShell session holding @composeB.
if ($MyInvocation.InvocationName -ne '.') { throw 'Dot-source this script.' }
$oldPreference = $ErrorActionPreference
$ErrorActionPreference = 'Stop'
$caFile = $null
try {
  foreach ($key in @('B_LOCAL_TENANT','B_IDENTITY_ISSUER','B_LOCAL_SUBJECT')) {
    if (-not [Environment]::GetEnvironmentVariable($key, 'Process')) { throw "Missing $key" }
  }
  $source = (Resolve-Path 'infra/local/modulo-b/Prepare-Mpc574.ps1').Path
  $pt = $null; $pe = $null
  $ast = [System.Management.Automation.Language.Parser]::ParseFile($source, [ref]$pt, [ref]$pe)
  if ($pe.Count) { throw 'Helper parsing failed.' }
  foreach ($name in @('Invoke-Mpc574Https', 'Convert-Mpc574Base64Url')) {
    $fn = $ast.Find({ param($node) $node -is [System.Management.Automation.Language.FunctionDefinitionAst] -and ($node.Name -replace '^global:', '') -eq $name }, $true)
    if (-not $fn) { throw "Missing helper $name" }
    Invoke-Expression $fn.Extent.Text
  }
  $caFile = [IO.Path]::GetTempFileName()
  $publicCa = docker exec mentora-b-academic-service-1 cat /run/identity-trust/ca.pem
  if ($LASTEXITCODE -ne 0 -or -not $publicCa) { throw 'Identity public CA unavailable.' }
  [IO.File]::WriteAllText($caFile, (($publicCa -join "`n") + "`n"), [Text.Encoding]::ASCII)
  $port = if ($env:IDENTITY_PORT) { [int]$env:IDENTITY_PORT } else { 8081 }
  $identity = "https://localhost:$port"
  $jwks = Invoke-Mpc574Https 'Identity JWKS' $caFile "$identity/oauth2/jwks" 'GET' @{}
  $name = Read-Host 'Username of the original authorized administrator'
  $password = [Net.NetworkCredential]::new('', (Read-Host 'Administrator password' -AsSecureString)).Password
  $code = [Net.NetworkCredential]::new('', (Read-Host 'Administrator TOTP' -AsSecureString)).Password
  if ($code -notmatch '^\d{6}$') { throw 'TOTP must contain six digits.' }
  $session = Invoke-Mpc574Https 'Administrator authentication' $caFile "$identity/v1/emergency-sessions" 'POST' @{body=@{username=$name;password=$password;code=$code}}
  $parts = $session.accessToken.Split('.')
  if ($parts.Count -ne 3) { throw 'Invalid JWT.' }
  $header = [Text.Encoding]::UTF8.GetString((Convert-Mpc574Base64Url $parts[0])) | ConvertFrom-Json
  $claims = [Text.Encoding]::UTF8.GetString((Convert-Mpc574Base64Url $parts[1])) | ConvertFrom-Json
  $keys = @($jwks.keys | Where-Object { $_.kid -eq $header.kid -and $_.kty -eq 'RSA' })
  if ($header.alg -ne 'RS256' -or $keys.Count -ne 1) { throw 'JWT key rejected.' }
  $parameters = [Security.Cryptography.RSAParameters]::new()
  $parameters.Modulus = Convert-Mpc574Base64Url $keys[0].n
  $parameters.Exponent = Convert-Mpc574Base64Url $keys[0].e
  $rsa = [Security.Cryptography.RSA]::Create()
  try {
    $rsa.ImportParameters($parameters)
    $valid = $rsa.VerifyData([Text.Encoding]::ASCII.GetBytes("$($parts[0]).$($parts[1])"), (Convert-Mpc574Base64Url $parts[2]), [Security.Cryptography.HashAlgorithmName]::SHA256, [Security.Cryptography.RSASignaturePadding]::Pkcs1)
  } finally { $rsa.Dispose() }
  if (-not $valid -or $claims.iss -cne $env:B_IDENTITY_ISSUER -or $claims.tid -cne $env:B_LOCAL_TENANT -or @($claims.aud) -cnotcontains 'mentora-api' -or @($claims.roles) -cnotcontains 'ADM' -or [long]$claims.exp -le [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()) { throw 'Administrator JWT validation failed.' }
  $original = [guid]::Parse($claims.sub).ToString()
  $load = Invoke-Mpc574Https 'Load user lookup' $caFile "$identity/v1/users?username=mpcload733" 'GET' @{token=$session.accessToken}
  $loadId = [guid]::Parse($load.userId).ToString()
  if ($loadId -eq $original) { throw 'Load and administrator subjects are identical.' }
  $global:MPC733OriginalSubject = $original
  $global:MPC733LoadSubject = $loadId
  Write-Host "Original recovered and load account found: $true"
  Write-Host "Active subject is load account: $($env:B_LOCAL_SUBJECT -eq $loadId)"
  Write-Host "Active subject is original administrator: $($env:B_LOCAL_SUBJECT -eq $original)"
  Write-Host 'No services, policies or authorization were changed.'
} finally {
  if ($caFile -and (Test-Path -LiteralPath $caFile)) { Remove-Item -LiteralPath $caFile -Force }
  Remove-Variable password,code,session,parts -ErrorAction SilentlyContinue
  $ErrorActionPreference = $oldPreference
}
