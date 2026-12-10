<#
Creates the role Keycloak uses in its RDS database, with the password kept in Secrets Manager,
through a tunnel over the bastion. Run it after qa-keycloak-secrets.ps1 and before deploying
Keycloak. It can be run again.
#>
param(
    # One of the outputs instance_ids of 57-connectivity.
    [Parameter(Mandatory = $true)][string]$BastionInstanceId,
    # Outputs database_address and database_master_secret_arn of 67-keycloak-data.
    [Parameter(Mandatory = $true)][string]$DatabaseAddress,
    [Parameter(Mandatory = $true)][string]$MasterSecretArn
)
. "$PSScriptRoot\qa-common.ps1"

$master = Get-SecretText $MasterSecretArn | ConvertFrom-Json
$password = Get-SecretText $KeycloakSecretNames.DatabasePassword

$sql = (Get-Content -Raw "$PSScriptRoot\sql\keycloak-roles.sql").Replace("__PASSWORD__", $password)

$tunnel = Open-Tunnel $BastionInstanceId $DatabaseAddress 5432 15433
try {
    Invoke-Psql $master.username $master.password 15433 $sql keycloak
} finally {
    Close-Tunnel $tunnel
}
