<#
Creates the roles audit-service uses in its RDS database, with the passwords kept in Secrets
Manager, through a tunnel over the bastion. Run it after qa-audit-secrets.ps1 and before deploying
the service. It can be run again.
#>
param(
    # One of the outputs instance_ids of 57-connectivity.
    [Parameter(Mandatory = $true)][string]$BastionInstanceId,
    # Outputs database_address and database_master_secret_arn of 63-audit-data.
    [Parameter(Mandatory = $true)][string]$DatabaseAddress,
    [Parameter(Mandatory = $true)][string]$MasterSecretArn
)
. "$PSScriptRoot\qa-common.ps1"

$master = Get-SecretText $MasterSecretArn | ConvertFrom-Json
$app = Get-SecretText $AuditSecretNames.AppPassword
$migration = Get-SecretText $AuditSecretNames.MigrationPassword

$sql = (Get-Content -Raw "$PSScriptRoot\sql\audit-roles.sql").Replace("__MIGRATION__", $migration).Replace("__APP__", $app)

$tunnel = Open-Tunnel $BastionInstanceId $DatabaseAddress 5432 15432
try {
    Invoke-Psql $master.username $master.password 15432 $sql "aud"
} finally {
    Close-Tunnel $tunnel
}
