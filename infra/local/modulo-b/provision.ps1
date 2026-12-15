param([Parameter(Mandatory = $true)][string]$PostgresContainer,
      [Parameter(Mandatory = $true)][string]$AdminUser)
$ErrorActionPreference = 'Stop'
$services = @(
  @('PEO','people','peo'), @('ACA','academic','aca'), @('ADM','admissions','adm'),
  @('ENR','enrollment','enr'), @('SCH','schedule','sch'), @('MSG','messaging','msg'),
  @('FAM','family_engagement','fam'), @('WEL','wellbeing','wel'),
  @('CNV','coexistence','cnv'), @('DOC','official_document','doc')
)
foreach ($entry in $services) {
  foreach ($suffix in @('DB_PASSWORD','DB_MIGRATION_PASSWORD')) {
    $name = "$($entry[0])_$suffix"
    if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name))) {
      throw "Missing environment variable $name; nothing was provisioned."
    }
  }
}
$sql = Get-Content -Raw -Encoding UTF8 (Join-Path $PSScriptRoot 'provision-database.sql')
try {
  foreach ($entry in $services) {
    $env:MPC573_APP_PASSWORD = [Environment]::GetEnvironmentVariable("$($entry[0])_DB_PASSWORD")
    $env:MPC573_MIGRATOR_PASSWORD = [Environment]::GetEnvironmentVariable("$($entry[0])_DB_MIGRATION_PASSWORD")
    Write-Host "Provisioning $($entry[1])"
    $sql | docker exec -i -e MPC573_APP_PASSWORD -e MPC573_MIGRATOR_PASSWORD $PostgresContainer `
      psql -X -q -U $AdminUser -d postgres -v "db_name=$($entry[1])" `
      -v "app_role=$($entry[2])_app" -v "migrator_role=$($entry[2])_migrator"
    if ($LASTEXITCODE -ne 0) { throw "Provisioning failed for $($entry[1]); preceding databases may already exist." }
  }
} finally {
  Remove-Item Env:MPC573_APP_PASSWORD -ErrorAction SilentlyContinue
  Remove-Item Env:MPC573_MIGRATOR_PASSWORD -ErrorAction SilentlyContinue
}
