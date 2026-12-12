<#
Marks the institution of the installation as ACTIVE in Valkey. Until tenant-service writes it, the
authorizer rejects every request with a token without this key (authorizer contract). Run it after
identity-service has started once, because it generates the identifier of the institution, and again
if Valkey loses its data. For QA with fictitious data only.
#>
param(
    # One of the outputs instance_ids of 57-connectivity.
    [Parameter(Mandatory = $true)][string]$BastionInstanceId,
    # Outputs database_address, valkey_endpoint and valkey_secret_arn of 66-identity-data.
    [Parameter(Mandatory = $true)][string]$DatabaseAddress,
    [Parameter(Mandatory = $true)][string]$ValkeyAddress,
    [Parameter(Mandatory = $true)][string]$ValkeySecretArn
)
. "$PSScriptRoot\qa-common.ps1"

$app = Get-SecretText $SecretNames.AppPassword
$valkeyUrl = [Uri](Get-SecretText $ValkeySecretArn | ConvertFrom-Json).url

$tunnel = Open-Tunnel $BastionInstanceId $DatabaseAddress 5432 15432
try {
    $institution = Invoke-Psql "idn_app" $app 15432 "select institution_id from idn.installation;"
} finally {
    Close-Tunnel $tunnel
}
if ($institution -notmatch "^[0-9a-f-]{36}$") { throw "identity-service has not created the installation yet." }

$tunnel = Open-Tunnel $BastionInstanceId $ValkeyAddress 6379 16379
$env:REDISCLI_AUTH = $valkeyUrl.UserInfo.TrimStart(":")
try {
    # The certificate names the private address, not the end of the tunnel, so it is not verified
    # here; the tunnel itself is encrypted up to the bastion.
    docker run --rm -e REDISCLI_AUTH valkey/valkey:8-alpine valkey-cli --tls --insecure `
        -h host.docker.internal -p 16379 SET "mp:authz:v1:institution:$institution" ACTIVE
    Assert-LastCommand "Writing the state of the institution"
} finally {
    Remove-Item Env:REDISCLI_AUTH
    Close-Tunnel $tunnel
}
