output "security_group_id" {
  value = aws_security_group.this.id
}

output "endpoint" {
  value = aws_elasticache_replication_group.this.primary_endpoint_address
}

output "secret_arn" {
  description = "Secret with the address and password, in the url key."
  value       = aws_secretsmanager_secret.this.arn
}
