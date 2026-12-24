<#
Creates in Secrets Manager the secrets of identity-service. What already exists is kept, so it can be
run again. Run it after 66-identity-data, with the credentials of the laboratory in the terminal and
the local image of identity-service built (docker compose build identity-service), whose openssl
generates the signing key.

Prints names and ARNs; never a secret value.
#>
param(
    # Output valkey_secret_arn of 66-identity-data.
    [Parameter(Mandatory = $true)][string]$ValkeySecretArn
)
. "$PSScriptRoot\qa-common.ps1"

$arns = [ordered]@{}
$arns.IDN_SIGNING_KEY = New-SecretIfMissing $SecretNames.SigningKey {
    $pem = docker run --rm --network none --entrypoint openssl mentorapredict/identity-service:local `
        genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072
    Assert-LastCommand "Generating the signing key"
    ($pem -join "`n") + "`n"
}
$arns.IDN_EMERGENCY_KEY = New-SecretIfMissing $SecretNames.EmergencyKey {
    [Convert]::ToBase64String((New-RandomBytes 32))
}
$arns.IDN_PROVIDER_SECRETS_KEY = New-SecretIfMissing $SecretNames.ProviderKey {
    [Convert]::ToBase64String((New-RandomBytes 32))
}
$arns.DB_PASSWORD = New-SecretIfMissing $SecretNames.AppPassword { New-Password }
$arns.DB_MIGRATION_PASSWORD = New-SecretIfMissing $SecretNames.MigrationPassword { New-Password }
$arns.IDN_FIRST_ADMINISTRATOR_PASSWORD = New-SecretIfMissing $SecretNames.AdminPassword {
    Read-TemporaryPassword "Temporary password of adminmentorapredict (8 characters or more)" 8
}

Write-Output ""
Write-Output "secrets of identity-service in 60-platform:"
$arns.GetEnumerator() | ForEach-Object { Write-Output ('  {0} = "{1}"' -f $_.Key, $_.Value) }
Write-Output ('  IDN_VALKEY_URL = "{0}:url::"' -f $ValkeySecretArn)
