# Dot-source only after mpc733-identity-interactive.ps1 succeeded, in the same terminal.
if ($MyInvocation.InvocationName -ne '.') { throw 'Dot-source in the same terminal as the first step.' }
$mpc733PreviousPreference = $ErrorActionPreference
$ErrorActionPreference = 'Stop'
$mpc733Ca = $null; $mpc733PeoCa = $null
try {
  if (-not $global:MPC733OriginalSubject -or -not $global:MPC733LoadSubject -or -not $global:MPC733Tenant) { throw 'Missing verified subjects; run the first step.' }
  if ($env:B_LOCAL_SUBJECT -cne $global:MPC733OriginalSubject -or $env:B_LOCAL_TENANT -cne $global:MPC733Tenant) { throw 'Current Compose subject or tenant differs from verified original.' }
  if (-not (Get-Variable composeB -ErrorAction SilentlyContinue) -or -not $composeB) { throw 'Original Compose arguments @composeB are missing.' }
  if (-not (Get-Command Test-Mpc733Jwt -ErrorAction SilentlyContinue)) { throw 'Verified JWT helper missing; use the original terminal.' }
  $mpc733Ca = [IO.Path]::GetTempFileName(); $mpc733PeoCa = [IO.Path]::GetTempFileName()
  $identityCa = docker exec mentora-b-academic-service-1 cat /run/identity-trust/ca.pem
  if ($LASTEXITCODE -ne 0 -or -not $identityCa) { throw 'Identity CA unavailable.' }
  $peoCa = docker exec mentora-b-people-service-1 cat /run/peo-crypto/keys/ca-strict.crt
  if ($LASTEXITCODE -ne 0 -or -not $peoCa) { throw 'PEO CA unavailable.' }
  [IO.File]::WriteAllText($mpc733Ca, (($identityCa -join "`n") + "`n"), [Text.Encoding]::ASCII)
  [IO.File]::WriteAllText($mpc733PeoCa, (($peoCa -join "`n") + "`n"), [Text.Encoding]::ASCII)
  $env:B_LOCAL_SUBJECT = $global:MPC733LoadSubject
  docker compose @composeB config --quiet
  if ($LASTEXITCODE -ne 0) { throw 'Compose configuration invalid; services not recreated.' }
  docker compose @composeB up -d --no-deps --force-recreate --wait academic-service people-service
  if ($LASTEXITCODE -ne 0) { throw 'Service recreation failed; restore original subject before further work.' }
  $identityPort = if ($env:IDENTITY_PORT) { [int]$env:IDENTITY_PORT } else { 8081 }
  $peoPort = if ($env:PEO_PORT) { [int]$env:PEO_PORT } else { 8082 }
  $identity = "https://localhost:$identityPort"
  $loadPassword = [Net.NetworkCredential]::new('', (Read-Host 'Dedicated mpcload733 password' -AsSecureString)).Password
  $methods = Invoke-Mpc574Https 'Login methods' $mpc733Ca "$identity/v1/login-methods" 'GET' @{}
  $method = @($methods.methods | Where-Object { $_.kind -eq 'LOCAL' })
  if ($method.Count -ne 1) { throw 'LOCAL method unavailable.' }
  $login = Invoke-Mpc574Https 'Dedicated login' $mpc733Ca "$identity/v1/sessions" 'POST' @{body=@{username='mpcload733';password=$loadPassword;methodId=$method[0].id;client='MOBILE'}}
  Test-Mpc733Jwt $login.accessToken $global:MPC733LoadSubject
  $result = Invoke-Mpc574Https 'ACA positive read' $mpc733PeoCa "https://localhost:$peoPort/v1/academico/periodos" 'GET' @{token=$login.accessToken}
  if ($null -eq $result.elementos -or @($result.elementos).Count -lt 1) { throw 'Academic period fixture unavailable.' }
  Write-Host 'Dedicated subject authorized: ACA period read succeeded.'
  Write-Host 'To revert: $env:B_LOCAL_SUBJECT = $MPC733OriginalSubject'
  Write-Host 'Then run: docker compose @composeB up -d --no-deps --force-recreate --wait academic-service people-service'
} catch {
  Write-Warning 'Stop here. Original subject remains in $MPC733OriginalSubject; restore and recreate using the original Compose configuration if needed.'
  throw
} finally {
  foreach ($path in @($mpc733Ca,$mpc733PeoCa)) { if ($path -and (Test-Path -LiteralPath $path)) { Remove-Item -LiteralPath $path -Force } }
  Remove-Variable loadPassword,login,result -ErrorAction SilentlyContinue
  $ErrorActionPreference = $mpc733PreviousPreference
}
