output "service_name" {
  value = aws_ecs_service.this.name
}

output "task_security_group_id" {
  value = aws_security_group.task.id
}

output "database_arn" {
  value = aws_db_instance.this.arn
}

output "database_address" {
  value = aws_db_instance.this.address
}

output "log_group_name" {
  value = aws_cloudwatch_log_group.this.name
}
