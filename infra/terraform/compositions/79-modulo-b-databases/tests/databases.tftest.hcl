mock_provider "aws" {
  mock_data "aws_secretsmanager_secret_version" {
    defaults = { secret_string = "{\"username\":\"test_admin\",\"password\":\"test-only\"}" }
  }
}
mock_provider "postgresql" {}

variables {
  region            = "us-east-1"
  database_host     = "db.example.invalid"
  database_ca_path  = "/tmp/test-ca.pem"
  master_secret_arn = "arn:aws:secretsmanager:us-east-1:123456789012:secret:master"
  service_secret_arns = {
    PEO = { runtime = "arn:aws:secretsmanager:us-east-1:123456789012:secret:peo-runtime", migration = "arn:aws:secretsmanager:us-east-1:123456789012:secret:peo-migration" }
    ACA = { runtime = "arn:aws:secretsmanager:us-east-1:123456789012:secret:aca-runtime", migration = "arn:aws:secretsmanager:us-east-1:123456789012:secret:aca-migration" }
  }
}
run "isolated_databases" {
  command = plan
  assert {
    condition     = toset(keys(output.databases)) == toset(["PEO", "ACA"]) && output.databases.PEO.name == "people" && output.databases.ACA.name == "academic"
    error_message = "Only the two catalog databases must be planned."
  }
  assert {
    condition     = output.databases.PEO.runtime_role == "peo_app" && output.databases.PEO.migration_role == "peo_migrator" && output.databases.ACA.runtime_role == "aca_app" && output.databases.ACA.migration_role == "aca_migrator"
    error_message = "Database roles must match the migrations."
  }
  assert {
    condition     = alltrue([for role in postgresql_role.runtime : !role.superuser && !role.bypass_row_level_security && !role.create_database && !role.create_role])
    error_message = "Runtime roles must not bypass RLS or administer roles/databases."
  }
  assert {
    condition     = alltrue([for grant in postgresql_grant.database_public : length(grant.privileges) == 0]) && alltrue([for grant in postgresql_grant.database_runtime : grant.privileges == toset(["CONNECT"])])
    error_message = "PUBLIC has no database access and runtime has only CONNECT."
  }
}
