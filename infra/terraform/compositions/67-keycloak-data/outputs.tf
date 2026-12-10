output "database_security_group_id" {
  value = module.database.security_group_id
}

output "database_address" {
  value = module.database.address
}

output "database_master_secret_arn" {
  value = module.database.master_secret_arn
}

output "database_arn" {
  value = module.database.arn
}
