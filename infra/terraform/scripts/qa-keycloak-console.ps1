<#
Gives the administration console of Keycloak its own address, the one of the tunnel. Without it the
console sends its sign-in to the public address, where the master realm answers 404. Keycloak keeps
it in its database: run it once, after its first start and before deleting the user admin, with the
credentials of the laboratory in the terminal.
#>
param(
    [Parameter(Mandatory)] [string]$BastionInstanceId,
    [Parameter(Mandatory)] [string]$AlbAddress,
    # The port of KC_HOSTNAME_ADMIN. Stop a local Keycloak that is using it.
    [int]$LocalPort = 8180
)
. "$PSScriptRoot\qa-common.ps1"

$password = Get-SecretText $KeycloakSecretNames.ConsolePassword
$address = "http://localhost:$LocalPort/auth"
$tunnel = Open-Tunnel $BastionInstanceId $AlbAddress 80 $LocalPort
try {
    $answer = Invoke-RestMethod -Method Post "$address/realms/master/protocol/openid-connect/token" -Body @{
        grant_type = "password"; client_id = "admin-cli"; username = "admin"; password = $password
    }
    $change = @{ attributes = @{ frontendUrl = $address } } | ConvertTo-Json
    Invoke-RestMethod -Method Put "$address/admin/realms/master" -ContentType "application/json" `
        -Headers @{ Authorization = "Bearer $($answer.access_token)" } -Body $change | Out-Null
} finally {
    Close-Tunnel $tunnel
}

Write-Output "The console of Keycloak now signs in at $address/admin/ through the tunnel."
