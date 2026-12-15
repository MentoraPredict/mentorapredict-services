# MPC-733: dedicated local load identity

These are prepared operator commands only. Nothing was executed or created. The existing synthetic PEO/ACA policy authorizes exactly the configured tenant and one subject. Do not use rector as the load account. Account creation and changing `B_LOCAL_SUBJECT` require separate explicit approval; do not run the conditional commands before approval. Preserve the existing private Compose variables, TLS material, usage counter and all volumes. Do not print credentials, tokens or full HTTP responses.

Prerequisites: run in the same PowerShell session in which `Invoke-Mpc574Https` was loaded and the original `@composeB`, `B_LOCAL_TENANT` and `B_LOCAL_SUBJECT` were restored. Confirm the original overlays and project. Review the public CA fingerprints through a separate trusted channel before trusting or using them. The first commands read public certificates only:

```powershell
$identityCa = Join-Path $env:TEMP 'mpc733-identity-ca.pem'
$peoCa = Join-Path $env:TEMP 'mpc733-peo-ca.pem'
docker exec mentora-b-academic-service-1 cat /run/identity-trust/ca.pem | Set-Content -Encoding ascii $identityCa
if ($LASTEXITCODE -ne 0) { throw 'Identity CA unavailable' }
docker exec mentora-b-people-service-1 cat /run/peo-crypto/keys/ca-strict.crt | Set-Content -Encoding ascii $peoCa
if ($LASTEXITCODE -ne 0) { throw 'PEO CA unavailable' }
$identity = 'https://localhost:8081'
$peo = 'https://localhost:8082'
curl.exe --fail --silent --show-error --cacert $identityCa "$identity/oauth2/jwks" -o NUL
if ($LASTEXITCODE -ne 0) { throw 'Identity TLS failed' }
curl.exe --fail --silent --show-error --cacert $peoCa "$peo/actuator/health" -o NUL
if ($LASTEXITCODE -ne 0) { throw 'PEO TLS failed' }
```

Adjust ports only to the verified running installation. The functional `Test-Mpc574Academic` already passed; do not repeat it. For account lookup, an operator enters an existing unexpired administrative bearer privately (for example from an authorized admin session). This checks user existence only, not login or role:

```powershell
$adminToken = [Net.NetworkCredential]::new('', (Read-Host 'Admin bearer' -AsSecureString)).Password
$loadName = Read-Host 'Dedicated synthetic username (not rector)'
if ($loadName -eq 'rector' -or $loadName -cnotmatch '^[a-z]+([1-9][0-9]*)?$') { throw 'Invalid load username' }
$user = Invoke-Mpc574Https 'Identity user lookup' $identityCa "$identity/v1/users?username=$loadName" 'GET' @{token=$adminToken}
$loadSubject = [guid]::Parse($user.userId).ToString()
```

A 404 means this username is unavailable as an existing account. The authorized alternative, **only after approval**, uses the official ADM-only endpoint. Do not invoke this if the account already exists: repeating the request before activation invalidates its previous temporary password. The returned object remains in memory; its temporary password appears only once. The operator must protect the terminal and process memory:

```powershell
$created = Invoke-Mpc574Https 'Create load account' $identityCa "$identity/v1/administrative-accounts" 'POST' @{token=$adminToken;body=@{username=$loadName}}
$loadSubject = [guid]::Parse($created.userId).ToString()
$tempPassword = $created.temporaryPassword
```

Activate by calling `/v1/sessions` with `client=MOBILE`, `methodId` from `/v1/login-methods`, the temporary password and `newPassword`; this both changes the password and starts a session. Only if the installation's current policy already allows ADM password login; do not enable its exception as part of this task. Choose a valid new password privately. If the account exists, omit `newPassword` and use its current password instead. Avoid repeated attempts: five failures may lock it. Example activation, only after account creation was approved:

```powershell
$methods = Invoke-Mpc574Https 'Login methods' $identityCa "$identity/v1/login-methods" 'GET' @{}
$method = @($methods.methods | Where-Object { $_.kind -eq 'LOCAL' })
if ($method.Count -ne 1) { throw 'LOCAL login method unavailable' }
$newPassword = [Net.NetworkCredential]::new('', (Read-Host 'New dedicated password' -AsSecureString)).Password
$login = Invoke-Mpc574Https 'Dedicated login' $identityCa "$identity/v1/sessions" 'POST' @{body=@{username=$loadName;password=$tempPassword;newPassword=$newPassword;methodId=$method[0].id;client='MOBILE'}}
$renewed = Invoke-Mpc574Https 'Dedicated renewal' $identityCa "$identity/v1/sessions/renewal" 'POST' @{body=@{refreshToken=$login.refreshToken}}
if (-not $renewed.accessToken -or -not $renewed.refreshToken) { throw 'Renewable session unavailable' }
```

For an existing account, test its current credentials once and renewal without changing its password:

```powershell
$methods = Invoke-Mpc574Https 'Login methods' $identityCa "$identity/v1/login-methods" 'GET' @{}
$method = @($methods.methods | Where-Object { $_.kind -eq 'LOCAL' })
if ($method.Count -ne 1) { throw 'LOCAL login method unavailable' }
$currentPassword = [Net.NetworkCredential]::new('', (Read-Host 'Dedicated password' -AsSecureString)).Password
$login = Invoke-Mpc574Https 'Dedicated login' $identityCa "$identity/v1/sessions" 'POST' @{body=@{username=$loadName;password=$currentPassword;methodId=$method[0].id;client='MOBILE'}}
$renewed = Invoke-Mpc574Https 'Dedicated renewal' $identityCa "$identity/v1/sessions/renewal" 'POST' @{body=@{refreshToken=$login.refreshToken}}
if (-not $renewed.accessToken -or -not $renewed.refreshToken) { throw 'Renewable session unavailable' }
```

Validate the returned signed JWT issuer, audience, `tid`, ADM role and `sub` using the trusted JWKS and existing `Test-Mpc574Academic` validation approach; decoding claims alone does not validate a signature. The `sub` must equal `$loadSubject` and `tid` the actual `B_LOCAL_TENANT`. The k6 smoke itself repeats the tenant and subject comparison and PEO/ACA independently verify tokens. If an already approved dedicated subject cannot authenticate under current policy, stop; no security override is implied. Session rotation invalidates the old refresh token. Close the current session with `POST /v1/sessions/closure` and its latest refresh token when the check is finished.

Before changing the subject, preserve its original value privately in the same PowerShell process. Changing the variable alone does not change a running service. **After approval only**, use the exact original Compose overlays and private environment; `@composeB` must include the verified original `-p`, `-f` and profile arguments:

```powershell
$originalSubject = $env:B_LOCAL_SUBJECT
$env:B_LOCAL_SUBJECT = $loadSubject
docker compose @composeB config --quiet
if ($LASTEXITCODE -ne 0) { throw 'Compose config failed; do not recreate' }
docker compose @composeB up -d --no-deps --force-recreate --wait academic-service people-service
if ($LASTEXITCODE -ne 0) { throw 'Recreation failed; investigate before proceeding' }
```

This changes the allowed subject in both PEO and ACA; it does not authorize two subjects simultaneously. Recreation can run Flyway on startup; confirm there are no pending migrations before approval. Preserve `$originalSubject` securely for rollback, including across terminal loss. Restoration, **after approval**:

```powershell
$env:B_LOCAL_SUBJECT = $originalSubject
docker compose @composeB config --quiet
if ($LASTEXITCODE -ne 0) { throw 'Compose config failed; do not recreate' }
docker compose @composeB up -d --no-deps --force-recreate --wait academic-service people-service
```

The seeded ACA period ID is `018f0000-0000-7000-8001-000000000001` only if the existing installation's tenant-scoped seed was verified. Select a PEO ID from a previously verified synthetic inventory, not by assuming all PEO rows are synthetic. An authorized existing ADM bearer can check both via REST without logging body or JWT:

```powershell
$personId = Read-Host 'Verified synthetic PEO UUID'
$periodId = '018f0000-0000-7000-8001-000000000001'
$person = Invoke-Mpc574Https 'PEO fixture' $peoCa "$peo/v1/personas/$personId" 'GET' @{token=$renewed.accessToken}
$period = Invoke-Mpc574Https 'ACA fixture' $peoCa "$peo/v1/academico/periodos/$periodId" 'GET' @{token=$renewed.accessToken}
if ($person.id -ne $personId -or $period.id -ne $periodId) { throw 'Fixture ID mismatch' }
```

ACA verification with the dedicated bearer succeeds only after the approved subject change and recreation; a 403 beforehand is expected. A PEO read proves existence, not that a record is synthetic or decrypted correctly.

For k6, its Go HTTP client uses the Windows system trust store; installing a root is a trust change and must be explicitly approved. After independently verifying the public certificate fingerprint, the operator can install the public PEO CA into the current user's Root store using `Import-Certificate -FilePath $peoCa -CertStoreLocation Cert:\\CurrentUser\\Root`. If Identity also uses a distinct CA, verify and trust that CA too. Do not trust unknown roots or disable TLS. Configure smoke variables and run only after all approvals as in MPC-733.md; `TENANT_A`, `ACA_SUBJECT_ID`, `PEO_PERSON_ID`, `ACA_PERIOD_ID` must correspond to the verified tenant, dedicated subject and fixture IDs. Clear temporary variables and environment credentials from the shell when finished. A durable write journal and a verified multi-tenant policy remain separate blockers.
