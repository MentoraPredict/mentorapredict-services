output "valkey_security_group_id" {
  value = module.valkey.security_group_id
}

output "valkey_endpoint" {
  value = module.valkey.endpoint
}

output "valkey_secret_arn" {
  value = module.valkey.secret_arn
}
