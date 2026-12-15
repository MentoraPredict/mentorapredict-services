output "databases" {
  description = "Database names, role names and secret references for MPC-582."
  value = {
    for code, service in module.catalog.services : code => {
      name                 = postgresql_database.service[code].name
      runtime_role         = postgresql_role.runtime[code].name
      migration_role       = postgresql_role.migration[code].name
      runtime_secret_arn   = var.service_secret_arns[code].runtime
      migration_secret_arn = var.service_secret_arns[code].migration
    }
  }
}
