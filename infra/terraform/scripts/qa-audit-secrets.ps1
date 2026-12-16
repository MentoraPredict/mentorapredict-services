<#
Creates in Secrets Manager the passwords of the database of audit-service and the key that signs its
checkpoints. What already exists is kept, so it can be run again. Run it with the credentials of the
laboratory in the terminal
and the local image of audit-service built (docker compose build audit-service), whose openssl
generates the signing key.

Prints names and ARNs; never a secret value.
#>
. "$PSScriptRoot\qa-common.ps1"

$app = New-SecretIfMissing $AuditSecretNames.AppPassword { New-Password }
$migration = New-SecretIfMissing $AuditSecretNames.MigrationPassword { New-Password }
$image = "mentorapredict/audit-service:local"
$signing = New-SecretIfMissing $AuditSecretNames.SigningKey {
    $pem = docker run --rm --network none --entrypoint openssl $image genpkey -algorithm ED25519
    Assert-LastCommand "Generating the signing key"
    ($pem -join "`n") + "`n"
}
# Taken from the stored private key, so the two always belong together.
$public = New-SecretIfMissing $AuditSecretNames.PublicKey {
    $pem = Get-SecretText $AuditSecretNames.SigningKey |
        docker run --rm -i --network none --entrypoint openssl $image pkey -pubout
    Assert-LastCommand "Deriving the public key"
    ($pem -join "`n") + "`n"
}

Write-Output ""
Write-Output "secrets of audit-service in 60-platform:"
Write-Output ('  DB_PASSWORD            = "{0}"' -f $app)
Write-Output ('  DB_MIGRATION_PASSWORD  = "{0}"' -f $migration)
Write-Output ('  AUD_SIGNING_KEY        = "{0}"' -f $signing)
Write-Output ('  AUD_SIGNING_PUBLIC_KEY = "{0}"' -f $public)
