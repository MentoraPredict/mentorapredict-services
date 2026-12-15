# Dot-source from the repository root so environment variables remain in this terminal.
if ($MyInvocation.InvocationName -ne '.') { throw 'Run with: . .\infra\local\modulo-b\Prepare-Mpc574.ps1' }
$mpc574ErrorPreference = $ErrorActionPreference
$ErrorActionPreference = 'Stop'
$mpc574CaFile = $null
function global:Invoke-Mpc574Https([string]$stage, [string]$caPath, [string]$url,
    [string]$method, [hashtable]$inputData) {
  $helper = @'
import json, re, ssl, sys, urllib.error, urllib.request
try:
    ca, url, method = sys.argv[1:4]
    incoming = json.load(sys.stdin)
    context = ssl.create_default_context(cafile=ca)
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), urllib.request.HTTPSHandler(context=context))
    headers = {}
    data = None
    if method == 'POST':
        headers['Content-Type'] = 'application/json'
        data = json.dumps(incoming['body']).encode('utf-8')
    if incoming.get('token'):
        headers['Authorization'] = 'Bearer ' + incoming['token']
    request = urllib.request.Request(url, data=data, headers=headers, method=method)
    with opener.open(request, timeout=20) as response:
        print(json.dumps({'status': response.status, 'body': json.load(response)}))
except urllib.error.HTTPError as error:
    print(json.dumps({'http': error.code, 'type': type(error).__name__}))
except Exception as error:
    reason = error.reason if isinstance(error, urllib.error.URLError) else error
    result = {'type': type(error).__name__, 'cause': type(reason).__name__}
    if isinstance(reason, ssl.SSLCertVerificationError):
        result['verify_code'] = reason.verify_code
        result['verify_message'] = re.sub(r'[^A-Za-z0-9 .,:_/-]', '?', reason.verify_message or '')[:180]
    print(json.dumps(result))
'@
  $OutputEncoding = [Text.UTF8Encoding]::new($false)
  $wire = $inputData | ConvertTo-Json -Compress -Depth 5
  $output = $wire | & python -c $helper $caPath $url $method
  if ($LASTEXITCODE -ne 0) { throw "$stage : Python HTTPS client failed (exit $LASTEXITCODE)." }
  try { $answer = ($output -join "`n") | ConvertFrom-Json } catch { throw "$stage : invalid HTTPS response." }
  if ($answer.status -ge 200 -and $answer.status -lt 300) { return $answer.body }
  $detail = "$stage : exception=$($answer.type)"
  if ($answer.http) { $detail += "; HTTP=$($answer.http)" }
  if ($answer.cause) { $detail += "; cause=$($answer.cause)" }
  if ($null -ne $answer.verify_code) { $detail += "; TLS verify_code=$($answer.verify_code); verify_message=$($answer.verify_message)" }
  throw $detail
}
try {
  $mpc574Files = @('-f','compose.modulo-b.yml','-f','compose.modulo-b.peo.yml','-f','compose.modulo-b.peo-crypto.yml','-f','compose.modulo-b.pki-setup.yml')
  $mpc574Pki = @'
set -eu
umask 077
files='/identity/server.crt /identity/server.key /aca/server.crt /aca/server.key /trust/ca.pem /trust/truststore.p12 /trust/password /trust/cursor'
any=0
all=1
for f in $files; do [ ! -e "$f" ] || any=1; [ -s "$f" ] || all=0; done
if [ "$any" = 1 ] && [ "$all" = 0 ]; then echo 'Incomplete MPC-574 TLS state; preserve volumes and investigate.' >&2; exit 1; fi
if [ "$any" = 0 ]; then
  [ -s /ca/ca.key ] && [ -s /ca/ca.crt ] || { echo 'Existing PEO CA unavailable.' >&2; exit 1; }
  work=$(mktemp -d /tmp/mpc574-XXXXXX)
  trap 'rm -rf "$work"' EXIT
  openssl x509 -x509toreq -in /ca/ca.crt -signkey /ca/ca.key -out "$work/ca.csr" 2>/dev/null
  printf '%s\n' 'basicConstraints=critical,CA:TRUE' 'keyUsage=critical,keyCertSign,cRLSign' 'subjectKeyIdentifier=hash' 'authorityKeyIdentifier=keyid:always' > "$work/ca.ext"
  openssl x509 -req -in "$work/ca.csr" -signkey /ca/ca.key -days 3650 -extfile "$work/ca.ext" -out /trust/ca.pem 2>/dev/null
  for service in identity aca; do
    if [ "$service" = identity ]; then name=identity-service; else name=academic-service; fi
    openssl req -new -newkey rsa:3072 -nodes -subj "/CN=$name" -keyout "/$service/server.key" -out "$work/$service.csr" 2>/dev/null
    printf '%s\n' 'basicConstraints=critical,CA:FALSE' 'keyUsage=critical,digitalSignature,keyEncipherment' 'extendedKeyUsage=serverAuth' "subjectAltName=DNS:$name,DNS:localhost" 'subjectKeyIdentifier=hash' 'authorityKeyIdentifier=keyid,issuer' > "$work/$service.ext"
    openssl x509 -req -in "$work/$service.csr" -CA /trust/ca.pem -CAkey /ca/ca.key -CAserial /trust/ca.srl -CAcreateserial -days 365 -extfile "$work/$service.ext" -out "/$service/server.crt" 2>/dev/null
  done
  openssl rand -hex 24 > /trust/password
  openssl rand -base64 32 > /trust/cursor
  STORE_PASSWORD=$(cat /trust/password); export STORE_PASSWORD
  keytool -importcert -noprompt -alias local-ca -file /trust/ca.pem -keystore /trust/truststore.p12 -storetype PKCS12 -storepass:env STORE_PASSWORD >/dev/null 2>&1
  chown 10001:10001 /identity/server.crt /identity/server.key /aca/server.crt /aca/server.key /trust/ca.pem /trust/truststore.p12
  chmod 400 /identity/server.crt /identity/server.key /aca/server.crt /aca/server.key /trust/ca.pem /trust/truststore.p12
fi
for service in identity aca; do
  if [ "$service" = identity ]; then name=identity-service; else name=academic-service; fi
  openssl verify -x509_strict -CAfile /trust/ca.pem -verify_hostname "$name" "/$service/server.crt" >/dev/null
  openssl verify -x509_strict -CAfile /trust/ca.pem -verify_hostname localhost "/$service/server.crt" >/dev/null
  openssl x509 -in "/$service/server.crt" -noout -checkend 0 >/dev/null
  openssl x509 -in "/$service/server.crt" -noout -ext keyUsage | grep -q 'Digital Signature'
  openssl x509 -in "/$service/server.crt" -noout -ext extendedKeyUsage | grep -q 'TLS Web Server Authentication'
  openssl x509 -in "/$service/server.crt" -noout -ext basicConstraints | grep -q 'CA:FALSE'
done
openssl x509 -in /trust/ca.pem -noout -ext keyUsage | grep -q 'Certificate Sign'
openssl x509 -in /trust/ca.pem -noout -ext basicConstraints | grep -q 'CA:TRUE'
STORE_PASSWORD=$(cat /trust/password); export STORE_PASSWORD
keytool -exportcert -rfc -alias local-ca -keystore /trust/truststore.p12 -storepass:env STORE_PASSWORD 2>/dev/null | openssl x509 -noout -fingerprint -sha256 > /tmp/mpc574-trust-fingerprint-$$
openssl x509 -in /trust/ca.pem -noout -fingerprint -sha256 | cmp -s - /tmp/mpc574-trust-fingerprint-$$
rm -f /tmp/mpc574-trust-fingerprint-$$
'@
  $mpc574Pki | docker compose @mpc574Files --profile mpc574-setup run --rm --no-deps -T --entrypoint /bin/sh mpc574-pki -c "tr -d '\r' | /bin/sh"
  if ($LASTEXITCODE -ne 0) { throw 'TLS preparation or validation failed; existing volumes were preserved.' }
  $mpc574Password = docker compose @mpc574Files --profile mpc574-setup run --rm --no-deps -T --entrypoint cat mpc574-pki /trust/password
  if ($LASTEXITCODE -ne 0) { throw 'Cannot read truststore configuration.' }
  $mpc574Cursor = docker compose @mpc574Files --profile mpc574-setup run --rm --no-deps -T --entrypoint cat mpc574-pki /trust/cursor
  if ($LASTEXITCODE -ne 0) { throw 'Cannot read cursor configuration.' }

  $mpc574Port = if ($env:IDENTITY_PORT) { [int]$env:IDENTITY_PORT } else { 8081 }
  $mpc574Base = "http://127.0.0.1:$mpc574Port"
  $mpc574Https = $false
  try {
    $mpc574Jwks = Invoke-RestMethod -Uri "$mpc574Base/oauth2/jwks" -TimeoutSec 5
  } catch {
    $mpc574Ca = docker compose @mpc574Files --profile mpc574-setup run --rm --no-deps -T --entrypoint cat mpc574-pki /trust/ca.pem
    if ($LASTEXITCODE -ne 0) { throw 'Cannot read public TLS trust anchor.' }
    $mpc574CaFile = [IO.Path]::GetTempFileName()
    [IO.File]::WriteAllText($mpc574CaFile, (($mpc574Ca -join "`n") + "`n"), [Text.Encoding]::ASCII)
    $mpc574Base = "https://localhost:$mpc574Port"
    $mpc574Jwks = Invoke-Mpc574Https 'Identity TLS/JWKS' $mpc574CaFile "$mpc574Base/oauth2/jwks" 'GET' @{}
    $mpc574Https = $true
  }
  $mpc574Name = Read-Host 'Identity emergency administrator username'
  $mpc574Secure = Read-Host 'Identity password' -AsSecureString
  $mpc574Code = Read-Host 'Identity TOTP code' -AsSecureString
  $mpc574PasswordText = [System.Net.NetworkCredential]::new('', $mpc574Secure).Password
  $mpc574CodeText = [System.Net.NetworkCredential]::new('', $mpc574Code).Password
  try {
    $mpc574Payload = @{ username = $mpc574Name; password = $mpc574PasswordText; code = $mpc574CodeText } | ConvertTo-Json -Compress
    if ($mpc574Https) {
      $mpc574Session = Invoke-Mpc574Https 'Identity authentication' $mpc574CaFile "$mpc574Base/v1/emergency-sessions" 'POST' @{body=@{username=$mpc574Name;password=$mpc574PasswordText;code=$mpc574CodeText}}
    } else {
      $mpc574Session = Invoke-RestMethod -Uri "$mpc574Base/v1/emergency-sessions" -Method Post -ContentType 'application/json' -Body $mpc574Payload
    }
  } catch {
    if ($mpc574Https) { throw }
    $status = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 }
    throw "Identity authentication: HTTP=$status; exception=$($_.Exception.GetType().Name)"
  }
  $mpc574Token = $mpc574Session.accessToken
  $mpc574Parts = $mpc574Token.Split('.')
  if ($mpc574Parts.Count -ne 3) { throw 'Invalid Identity JWT.' }
  function Convert-Mpc574Base64Url([string]$value) {
    $encoded = $value.Replace('-', '+').Replace('_', '/')
    $encoded = $encoded.PadRight($encoded.Length + ((4 - $encoded.Length % 4) % 4), '=')
    return ,([Convert]::FromBase64String($encoded))
  }
  $mpc574Header = [Text.Encoding]::UTF8.GetString((Convert-Mpc574Base64Url $mpc574Parts[0])) | ConvertFrom-Json
  $mpc574Claims = [Text.Encoding]::UTF8.GetString((Convert-Mpc574Base64Url $mpc574Parts[1])) | ConvertFrom-Json
  $mpc574Key = @($mpc574Jwks.keys | Where-Object { $_.kid -eq $mpc574Header.kid -and $_.kty -eq 'RSA' })
  if ($mpc574Header.alg -ne 'RS256' -or $mpc574Key.Count -ne 1) { throw 'Identity JWT key or algorithm rejected.' }
  $mpc574Params = [System.Security.Cryptography.RSAParameters]::new()
  $mpc574Params.Modulus = Convert-Mpc574Base64Url $mpc574Key[0].n
  $mpc574Params.Exponent = Convert-Mpc574Base64Url $mpc574Key[0].e
  $mpc574Rsa = [System.Security.Cryptography.RSA]::Create()
  try {
    $mpc574Rsa.ImportParameters($mpc574Params)
    $mpc574Valid = $mpc574Rsa.VerifyData([Text.Encoding]::ASCII.GetBytes("$($mpc574Parts[0]).$($mpc574Parts[1])"), (Convert-Mpc574Base64Url $mpc574Parts[2]), [System.Security.Cryptography.HashAlgorithmName]::SHA256, [System.Security.Cryptography.RSASignaturePadding]::Pkcs1)
  } finally { $mpc574Rsa.Dispose() }
  $mpc574Issuer = "http://localhost:$mpc574Port"
  if (-not $mpc574Valid -or $mpc574Claims.iss -cne $mpc574Issuer -or @($mpc574Claims.aud) -cnotcontains 'mentora-api' -or @($mpc574Claims.roles) -cnotcontains 'ADM' -or [long]$mpc574Claims.exp -le [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()) { throw 'Identity JWT claims rejected.' }
  $mpc574Tenant = [guid]::Parse($mpc574Claims.tid).ToString()
  $mpc574Subject = [guid]::Parse($mpc574Claims.sub).ToString()
  $mpc574Installation = docker compose -f compose.yml exec -T identity-postgres psql -X -qAt -U identity_local_admin -d identity -v ON_ERROR_STOP=1 -c 'SELECT institution_id FROM idn.installation WHERE singleton'
  if ($LASTEXITCODE -ne 0 -or ([guid]::Parse($mpc574Installation).ToString()) -cne $mpc574Tenant) { throw 'Identity tenant does not match installation.' }
  $env:B_IDENTITY_TLS_CERT_FILE = '/run/identity-tls/server.crt'
  $env:B_IDENTITY_TLS_KEY_FILE = '/run/identity-tls/server.key'
  $env:B_IDENTITY_HTTPS_JWKS = 'https://identity-service:8080/oauth2/jwks'
  $env:B_IDENTITY_ISSUER = $mpc574Issuer
  $env:B_IDENTITY_TRUSTSTORE_FILE = '/run/identity-trust/truststore.p12'
  $env:B_TRUSTSTORE_PASSWORD = $mpc574Password
  $env:B_ACA_TLS_CERT_FILE = '/run/aca-tls/server.crt'
  $env:B_ACA_TLS_KEY_FILE = '/run/aca-tls/server.key'
  $env:B_ACA_CA_FILE = '/run/identity-trust/ca.pem'
  $env:B_ACA_CURSOR_KEY_BASE64 = $mpc574Cursor
  $env:B_LOCAL_SUBJECT = $mpc574Subject
  $env:B_LOCAL_TENANT = $mpc574Tenant
  Write-Host 'MPC-574 TLS and local identity configuration prepared.'
} finally {
  if ($mpc574CaFile -and (Test-Path -LiteralPath $mpc574CaFile)) { Remove-Item -LiteralPath $mpc574CaFile -Force }
  Remove-Variable mpc574PasswordText,mpc574CodeText,mpc574Payload,mpc574Response,mpc574Session,mpc574Token,mpc574Parts,mpc574Secure,mpc574Code,mpc574Password,mpc574Cursor -ErrorAction SilentlyContinue
  $ErrorActionPreference = $mpc574ErrorPreference
}

function global:Test-Mpc574Academic {
  $ErrorActionPreference = 'Stop'
  $files = @('-f','compose.modulo-b.yml','-f','compose.modulo-b.peo.yml','-f','compose.modulo-b.peo-crypto.yml','-f','compose.modulo-b.pki-setup.yml')
  $caFile = $null
  $peoCaFile = $null
  try {
    $ca = docker compose @files --profile mpc574-setup run --rm --no-deps -T --entrypoint cat mpc574-pki /trust/ca.pem
    if ($LASTEXITCODE -ne 0) { throw 'Cannot read public CA.' }
    $caFile = [IO.Path]::GetTempFileName()
    [IO.File]::WriteAllText($caFile, (($ca -join "`n") + "`n"), [Text.Encoding]::ASCII)
    $peoCa = docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.peo-crypto.yml --profile peo exec -T people-service cat /run/peo-crypto/keys/ca-strict.crt
    if ($LASTEXITCODE -ne 0) { throw 'Cannot read PEO public CA.' }
    $peoCaFile = [IO.Path]::GetTempFileName()
    [IO.File]::WriteAllText($peoCaFile, (($peoCa -join "`n") + "`n"), [Text.Encoding]::ASCII)
    $identityPort = if ($env:IDENTITY_PORT) { [int]$env:IDENTITY_PORT } else { 8081 }
    $peoPort = if ($env:PEO_PORT) { [int]$env:PEO_PORT } else { 8082 }
    $identityUrl = "https://localhost:$identityPort"
    $jwks = Invoke-Mpc574Https 'Identity TLS/JWKS' $caFile "$identityUrl/oauth2/jwks" 'GET' @{}
    $name = Read-Host 'Identity emergency administrator username'
    $password = [System.Net.NetworkCredential]::new('', (Read-Host 'Identity password' -AsSecureString)).Password
    $code = [System.Net.NetworkCredential]::new('', (Read-Host 'Identity TOTP code' -AsSecureString)).Password
    if ($code -notmatch '^\d{6}$') { throw 'Identity credentials: TOTP must contain six digits.' }
    $body = @{username=$name;password=$password;code=$code}
    $session = Invoke-Mpc574Https 'Identity authentication' $caFile "$identityUrl/v1/emergency-sessions" 'POST' @{body=$body}
    $parts = $session.accessToken.Split('.')
    if ($parts.Count -ne 3) { throw 'Identity JWT validation: malformed token.' }
    $jwtHeader = [Text.Encoding]::UTF8.GetString((Convert-Mpc574Base64Url $parts[0])) | ConvertFrom-Json
    $claims = [Text.Encoding]::UTF8.GetString((Convert-Mpc574Base64Url $parts[1])) | ConvertFrom-Json
    $keys = @($jwks.keys | Where-Object { $_.kid -eq $jwtHeader.kid -and $_.kty -eq 'RSA' })
    if ($jwtHeader.alg -ne 'RS256' -or $keys.Count -ne 1) { throw 'Identity JWT validation: signing key rejected.' }
    $rsaParams = [Security.Cryptography.RSAParameters]::new()
    $rsaParams.Modulus = Convert-Mpc574Base64Url $keys[0].n
    $rsaParams.Exponent = Convert-Mpc574Base64Url $keys[0].e
    $rsa = [Security.Cryptography.RSA]::Create()
    try {
      $rsa.ImportParameters($rsaParams)
      $valid = $rsa.VerifyData([Text.Encoding]::ASCII.GetBytes("$($parts[0]).$($parts[1])"), (Convert-Mpc574Base64Url $parts[2]), [Security.Cryptography.HashAlgorithmName]::SHA256, [Security.Cryptography.RSASignaturePadding]::Pkcs1)
    } finally { $rsa.Dispose() }
    if (-not $valid -or $claims.iss -cne $env:B_IDENTITY_ISSUER -or $claims.tid -cne $env:B_LOCAL_TENANT -or $claims.sub -cne $env:B_LOCAL_SUBJECT -or @($claims.aud) -cnotcontains 'mentora-api' -or @($claims.roles) -cnotcontains 'ADM' -or [long]$claims.exp -le [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()) { throw 'Identity JWT validation: signature or claims rejected.' }
    $response = Invoke-Mpc574Https 'PEO–ACA request' $peoCaFile "https://localhost:$peoPort/v1/academico/periodos" 'GET' @{token=$session.accessToken}
    if ($null -eq $response.elementos) { throw 'Unexpected academic response.' }
    Write-Host 'Authenticated PEO–ACA read succeeded; returned periods:' @($response.elementos).Count
  } finally {
    if ($caFile -and (Test-Path -LiteralPath $caFile)) { Remove-Item -LiteralPath $caFile -Force }
    if ($peoCaFile -and (Test-Path -LiteralPath $peoCaFile)) { Remove-Item -LiteralPath $peoCaFile -Force }
    Remove-Variable password,code,body,session,parts,response -ErrorAction SilentlyContinue
  }
}
