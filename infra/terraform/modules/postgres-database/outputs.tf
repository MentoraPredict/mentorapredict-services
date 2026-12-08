output "security_group_id" {
  value = aws_security_group.this.id
}

output "address" {
  value = aws_db_instance.this.address
}

output "master_secret_arn" {
  description = "Secret that RDS keeps with the user name and password of the administrator."
  value       = try(aws_db_instance.this.master_user_secret[0].secret_arn, null)
}
