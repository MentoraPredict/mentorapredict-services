# Dot-source in the terminal containing the original private Compose variables.
# Uses only official Identity APIs; does not recreate services or change policies.
if ($MyInvocation.InvocationName -ne '.') { throw 'Dot-source this script so the original subject remains in the current terminal.' }
$mpc733PreviousPreference = $ErrorActionPreference
$ErrorActionPreference = 'Stop'
$mpc733Created = $false
$mpc733Ca = $null
try {
  foreach ($name in @('B_LOCAL_SUBJECT','B_LOCAL_TENANT','B_IDENTITY_ISSUER')) {
    if (-not [Environment]::GetEnvironmentVariable($name, 'Process')) { throw "Missing $name; restore the original Compose environment first." }
  }
  $global:MPC733OriginalSubject = [guid]::Parse($env:B_LOCAL_SUBJECT).ToString()
  $global:MPC733Tenant = [guid]::Parse($env:B_LOCAL_TENANT).ToString()
  $global:MPC733LoadSubject = $null
  $source = (Resolve-Path 'infra/local/modulo-b/Prepare-Mpc574.ps1').Path
  $parseTokens = $null; $parseErrors = $null
  $ast = [System.Management.Automation.Language.Parser]::ParseFile($source, [ref]$parseTokens, [ref]$parseErrors)
  if ($parseErrors.Count) { throw 'Existing helper script did not parse.' }
  foreach ($functionName in @('Invoke-Mpc574Https','Convert-Mpc574Base64Url')) {
    $fn = $ast.Find({ param($node) $node -is [System.Management.Automation.Language.FunctionDefinitionAst] -and ($node.Name -replace '^global:', '') -eq $functionName }, $true)
    if (-not $fn) { throw "Missing helper $functionName" }
    Invoke-Expression $fn.Extent.Text
  }
  $mpc733Ca = [IO.Path]::GetTempFileName()
  $publicCa = docker exec mentora-b-academic-service-1 cat /run/identity-trust/ca.pem
  if ($LASTEXITCODE -ne 0 -or -not $publicCa) { throw 'Existing Identity public CA unavailable.' }
  [IO.File]::WriteAllText($mpc733Ca, (($publicCa -join "`n") + "`n"), [Text.Encoding]::ASCII)
  $identityPort = if ($env:IDENTITY_PORT) { [int]$env:IDENTITY_PORT } else { 8081 }
  $identity = "https://localhost:$identityPort"
  $jwks = Invoke-Mpc574Https 'Identity JWKS' $mpc733Ca "$identity/oauth2/jwks" 'GET' @{}
  function Test-Mpc733Jwt([string]$jwt, [string]$expectedSubject) {
    $parts = $jwt.Split('.')
    if ($parts.Count -ne 3) { throw 'Malformed JWT.' }
    $header = [Text.Encoding]::UTF8.GetString((Convert-Mpc574Base64Url $parts[0])) | ConvertFrom-Json
    $claims = [Text.Encoding]::UTF8.GetString((Convert-Mpc574Base64Url $parts[1])) | ConvertFrom-Json
    $keys = @($jwks.keys | Where-Object { $_.kid -eq $header.kid -and $_.kty -eq 'RSA' })
    if ($header.alg -ne 'RS256' -or $keys.Count -ne 1) { throw 'JWT signing key rejected.' }
    $parameters = [Security.Cryptography.RSAParameters]::new()
    $parameters.Modulus = Convert-Mpc574Base64Url $keys[0].n
    $parameters.Exponent = Convert-Mpc574Base64Url $keys[0].e
    $rsa = [Security.Cryptography.RSA]::Create()
    try {
      $rsa.ImportParameters($parameters)
      $valid = $rsa.VerifyData([Text.Encoding]::ASCII.GetBytes("$($parts[0]).$($parts[1])"), (Convert-Mpc574Base64Url $parts[2]), [Security.Cryptography.HashAlgorithmName]::SHA256, [Security.Cryptography.RSASignaturePadding]::Pkcs1)
    } finally { $rsa.Dispose() }
    if (-not $valid -or $claims.iss -cne $env:B_IDENTITY_ISSUER -or $claims.tid -cne $global:MPC733Tenant -or $claims.sub -cne $expectedSubject -or @($claims.aud) -cnotcontains 'mentora-api' -or @($claims.roles) -cnotcontains 'ADM' -or [long]$claims.exp -le [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()) { throw 'JWT signature or required claims rejected.' }
  }
  $adminName = Read-Host 'Existing authorized administrator username (for provisioning only)'
  $adminPassword = [Net.NetworkCredential]::new('', (Read-Host 'Administrator password' -AsSecureString)).Password
  $code = [Net.NetworkCredential]::new('', (Read-Host 'Administrator TOTP' -AsSecureString)).Password
  if ($code -notmatch '^\d{6}$') { throw 'TOTP must have six digits.' }
  $admin = Invoke-Mpc574Https 'Administrator authentication' $mpc733Ca "$identity/v1/emergency-sessions" 'POST' @{body=@{username=$adminName;password=$adminPassword;code=$code}}
  Test-Mpc733Jwt $admin.accessToken $global:MPC733OriginalSubject
  $loadName = 'mpcload733'
  $existing = $null
  try { $existing = Invoke-Mpc574Https 'User lookup' $mpc733Ca "$identity/v1/users?username=$loadName" 'GET' @{token=$admin.accessToken} }
  catch { if ($_.Exception.Message -notmatch 'HTTP=404(?:;|$)') { throw } }
  if ($existing) {
    $global:MPC733LoadSubject = [guid]::Parse($existing.userId).ToString()
    $loadPassword = [Net.NetworkCredential]::new('', (Read-Host 'Existing load account password' -AsSecureString)).Password
    $temporary = $false
  } else {
    $loadPassword = [Net.NetworkCredential]::new('', (Read-Host 'Choose new load account password' -AsSecureString)).Password
    $confirmation = [Net.NetworkCredential]::new('', (Read-Host 'Repeat new load account password' -AsSecureString)).Password
    if (-not $loadPassword -or $loadPassword -cne $confirmation) { throw 'New passwords do not match.' }
    $created = Invoke-Mpc574Https 'Create load account' $mpc733Ca "$identity/v1/administrative-accounts" 'POST' @{token=$admin.accessToken;body=@{username=$loadName}}
    $mpc733Created = $true
    $global:MPC733LoadSubject = [guid]::Parse($created.userId).ToString()
    $temporary = $true
  }
  if ($global:MPC733LoadSubject -eq $global:MPC733OriginalSubject) { throw 'Load and original subjects must differ.' }
  $methods = Invoke-Mpc574Https 'Login methods' $mpc733Ca "$identity/v1/login-methods" 'GET' @{}
  $method = @($methods.methods | Where-Object { $_.kind -eq 'LOCAL' })
  if ($method.Count -ne 1) { throw 'Exactly one LOCAL method required.' }
  $body = @{username=$loadName;password=$loadPassword;methodId=$method[0].id;client='MOBILE'}
  if ($temporary) { $body.password = $created.temporaryPassword; $body.newPassword = $loadPassword }
  $login = Invoke-Mpc574Https 'Load session' $mpc733Ca "$identity/v1/sessions" 'POST' @{body=$body}
  Test-Mpc733Jwt $login.accessToken $global:MPC733LoadSubject
  $renewed = Invoke-Mpc574Https 'Load renewal' $mpc733Ca "$identity/v1/sessions/renewal" 'POST' @{body=@{refreshToken=$login.refreshToken}}
  if (-not $renewed.refreshToken -or -not $renewed.accessToken) { throw 'Renewal did not return both tokens.' }
  Test-Mpc733Jwt $renewed.accessToken $global:MPC733LoadSubject
  Write-Host 'Verified dedicated MOBILE session, refresh rotation and signed ADM tenant/subject claims.'
  Write-Host 'Original subject remains in $MPC733OriginalSubject; dedicated subject in $MPC733LoadSubject.'
  Write-Host 'No PEO/ACA subject or service configuration was changed.'
} catch {
  if ($mpc733Created) { Write-Warning 'Account creation occurred; activation or verification may be incomplete. Do not blindly recreate it.' }
  throw
} finally {
  if ($mpc733Ca -and (Test-Path -LiteralPath $mpc733Ca)) { Remove-Item -LiteralPath $mpc733Ca -Force }
  Remove-Variable adminPassword,code,admin,created,loadPassword,confirmation,body,login,renewed -ErrorAction SilentlyContinue
  $ErrorActionPreference = $mpc733PreviousPreference
}
