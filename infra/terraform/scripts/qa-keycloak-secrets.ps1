<#
Creates in Secrets Manager the secrets of Keycloak. What already exists is kept, so it can be run
again. Run it with the credentials of the laboratory in the terminal.

Prints names and ARNs; never a secret value.
#>
. "$PSScriptRoot\qa-common.ps1"

$database = New-SecretIfMissing $KeycloakSecretNames.DatabasePassword { New-Password }
$console = New-SecretIfMissing $KeycloakSecretNames.ConsolePassword { New-Password }
$client = New-SecretIfMissing $KeycloakSecretNames.ClientSecret { New-Password }
$administrator = New-SecretIfMissing $KeycloakSecretNames.AdministratorPassword {
    Read-TemporaryPassword "Temporary password of adminmentorapredict in Keycloak (12 characters or more)" 12
}

Write-Output ""
Write-Output "secrets of keycloak in 60-platform:"
Write-Output ('  KC_DB_PASSWORD                  = "{0}"' -f $database)
Write-Output ('  KC_BOOTSTRAP_ADMIN_PASSWORD     = "{0}"' -f $console)
Write-Output ('  MENTORA_IDENTITY_CLIENT_SECRET  = "{0}"' -f $client)
Write-Output ('  MENTORA_ADMINISTRATOR_PASSWORD  = "{0}"' -f $administrator)
Write-Output ""
Write-Output "secrets of identity-service in 60-platform:"
Write-Output ('  IDN_KEYCLOAK_CLIENT_SECRET = "{0}"' -f $client)
