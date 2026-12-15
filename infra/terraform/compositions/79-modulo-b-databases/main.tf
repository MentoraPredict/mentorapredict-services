provider "aws" {
  region = var.region
}

data "aws_secretsmanager_secret_version" "master" {
  secret_id = var.master_secret_arn
}
data "aws_secretsmanager_secret_version" "runtime" {
  for_each  = var.service_secret_arns
  secret_id = each.value.runtime
}
data "aws_secretsmanager_secret_version" "migration" {
  for_each  = var.service_secret_arns
  secret_id = each.value.migration
}

provider "postgresql" {
  host            = var.database_host
  port            = var.database_port
  database        = "postgres"
  username        = jsondecode(data.aws_secretsmanager_secret_version.master.secret_string).username
  password        = jsondecode(data.aws_secretsmanager_secret_version.master.secret_string).password
  sslmode         = "verify-full"
  sslrootcert     = var.database_ca_path
  superuser       = false
  connect_timeout = 10
}

module "catalog" {
  source = "../../modules/modulo-b-catalog"
}

resource "postgresql_role" "migration" {
  for_each                  = module.catalog.services
  name                      = each.value.database_owner_role
  login                     = true
  password                  = jsondecode(data.aws_secretsmanager_secret_version.migration[each.key].secret_string).password
  superuser                 = false
  create_database           = false
  create_role               = false
  replication               = false
  bypass_row_level_security = false
}
resource "postgresql_role" "runtime" {
  for_each                  = module.catalog.services
  name                      = each.value.database_app_role
  login                     = true
  password                  = jsondecode(data.aws_secretsmanager_secret_version.runtime[each.key].secret_string).password
  superuser                 = false
  create_database           = false
  create_role               = false
  replication               = false
  bypass_row_level_security = false
}
resource "postgresql_database" "service" {
  for_each = module.catalog.services
  name     = each.value.database_name
  owner    = postgresql_role.migration[each.key].name
  template = "template0"
  encoding = "UTF8"
}

# PostgreSQL grants CONNECT and TEMPORARY to PUBLIC by default. Remove both for
# these new databases; migrations grant table/function permissions explicitly.
resource "postgresql_grant" "database_public" {
  for_each    = module.catalog.services
  database    = postgresql_database.service[each.key].name
  role        = "public"
  object_type = "database"
  privileges  = []
}
resource "postgresql_grant" "database_runtime" {
  for_each    = module.catalog.services
  database    = postgresql_database.service[each.key].name
  role        = postgresql_role.runtime[each.key].name
  object_type = "database"
  privileges  = ["CONNECT"]
}
resource "postgresql_grant" "schema_public" {
  for_each    = module.catalog.services
  database    = postgresql_database.service[each.key].name
  role        = "public"
  schema      = "public"
  object_type = "schema"
  privileges  = []
}
resource "postgresql_grant" "schema_runtime" {
  for_each    = module.catalog.services
  database    = postgresql_database.service[each.key].name
  role        = postgresql_role.runtime[each.key].name
  schema      = "public"
  object_type = "schema"
  privileges  = ["USAGE"]
}
