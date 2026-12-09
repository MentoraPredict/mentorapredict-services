output "arn" {
  description = "What AWS Backup selects: the cluster in Aurora, the instance in RDS."
  value       = local.aurora ? aws_rds_cluster.this[0].arn : aws_db_instance.this[0].arn
}

output "security_group_id" {
  value = aws_security_group.this.id
}

output "address" {
  description = "Address of the writer."
  value       = local.aurora ? aws_rds_cluster.this[0].endpoint : aws_db_instance.this[0].address
}

output "master_secret_arn" {
  description = "Secret that RDS keeps with the user name and password of the administrator."
  value = try(
    aws_rds_cluster.this[0].master_user_secret[0].secret_arn,
    aws_db_instance.this[0].master_user_secret[0].secret_arn,
    null
  )
}
