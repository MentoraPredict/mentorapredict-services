output "service_arns" {
  description = "ECS service ARNs keyed by service name."
  value       = { for name, service in aws_ecs_service.service : name => service.id }
}
output "task_definition_arns" {
  description = "Fargate task definition ARNs keyed by service name."
  value       = { for name, task in aws_ecs_task_definition.service : name => task.arn }
}
output "task_role_arns" {
  description = "C-owned ECS task role ARNs keyed by service name."
  value       = { for name, role in aws_iam_role.task : name => role.arn }
}
output "task_security_group_ids" {
  description = "Private task security group IDs keyed by service name."
  value       = { for name, group in aws_security_group.task : name => group.id }
}
output "service_connect_namespace_arn" {
  description = "C-owned ECS Service Connect namespace ARN."
  value       = aws_service_discovery_http_namespace.modulo_c.arn
}
