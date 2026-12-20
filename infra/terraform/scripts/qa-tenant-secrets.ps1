<#
Creates in Secrets Manager the passwords of the database of tenant-service. What already exists is
kept, so it can be run again. Run it with the credentials of the laboratory in the terminal.

Prints names and ARNs; never a secret value.
#>
. "$PSScriptRoot\qa-common.ps1"

$app = New-SecretIfMissing $TenantSecretNames.AppPassword { New-Password }
$migration = New-SecretIfMissing $TenantSecretNames.MigrationPassword { New-Password }

Write-Output ""
Write-Output "secrets of tenant-service in 60-platform:"
Write-Output ('  DB_PASSWORD           = "{0}"' -f $app)
Write-Output ('  DB_MIGRATION_PASSWORD = "{0}"' -f $migration)
