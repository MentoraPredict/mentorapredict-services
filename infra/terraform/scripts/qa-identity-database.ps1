<#
Creates the roles identity-service uses in its RDS database, with the passwords kept in Secrets
Manager, through a tunnel over the bastion. Run it after qa-identity-secrets.ps1 and before deploying
the service. It can be run again.
#>
param(
    # One of the outputs instance_ids of 57-connectivity.
    [Parameter(Mandatory = $true)][string]$BastionInstanceId,
    # Outputs database_address and database_master_secret_arn of 66-identity-data.
    [Parameter(Mandatory = $true)][string]$DatabaseAddress,
    [Parameter(Mandatory = $true)][string]$MasterSecretArn
)
. "$PSScriptRoot\qa-common.ps1"

$master = Get-SecretText $MasterSecretArn | ConvertFrom-Json
$app = Get-SecretText $SecretNames.AppPassword
$migration = Get-SecretText $SecretNames.MigrationPassword

$sql = (Get-Content -Raw "$PSScriptRoot\sql\identity-roles.sql").Replace("__MIGRATION__", $migration).Replace("__APP__", $app)

$tunnel = Open-Tunnel $BastionInstanceId $DatabaseAddress 5432 15432
try {
    Invoke-Psql $master.username $master.password 15432 $sql
} finally {
    Close-Tunnel $tunnel
}
