<#
Keeps in the state bucket the variables of 60-platform that the deployment of GitHub Actions needs
(.github/DEPLOY.md). Run it after every manual apply of that layer, with the credentials of the
environment in the terminal and the layer initialized. The file holds names, addresses and ARNs of
secrets; never a secret value.
#>
param(
    [Parameter(Mandatory = $true)][string]$Bucket,
    # The variables file of 60-platform, in its folder.
    [string]$VarFile = "qa.tfvars"
)
. "$PSScriptRoot\qa-common.ps1"

$layer = Join-Path $PSScriptRoot "..\compositions\60-platform"
$names = Select-String -Path (Join-Path $layer "variables.tf") -Pattern '^variable "([a-z0-9_]+)"' |
    ForEach-Object { $_.Matches[0].Groups[1].Value }
$expression = "jsonencode({" + (($names | ForEach-Object { "$_ = var.$_" }) -join ", ") + "})"

# The console answers with the JSON written as a quoted string.
$answer = $expression | terraform "-chdir=$layer" console "-var-file=$VarFile"
Assert-LastCommand "Reading the variables of 60-platform"
$json = ($answer -join "") | ConvertFrom-Json
$null = $json | ConvertFrom-Json

$file = [IO.Path]::GetTempFileName()
try {
    [IO.File]::WriteAllText($file, $json)
    aws s3 cp $file "s3://$Bucket/deploy-config/60-platform.tfvars.json" --only-show-errors
    Assert-LastCommand "Uploading the configuration"
} finally {
    Remove-Item $file
}
Write-Output "Kept s3://$Bucket/deploy-config/60-platform.tfvars.json"
