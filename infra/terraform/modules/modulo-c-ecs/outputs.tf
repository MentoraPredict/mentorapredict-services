output "service_arns" {
  description = "ECS service ARNs keyed by service name."
  value       = { for name, service in aws_ecs_service.service : name => service.id }
}
output "task_definition_arns" {
  description = "Fargate task definition ARNs keyed by service name."
  value       = { for name, task in aws_ecs_task_definition.service : name => task.arn }
}
output "task_role_arns" {
  description = "ECS task role ARNs received from 80-modulo-c, keyed by service name."
  value       = var.task_role_arns
}
output "task_security_group_ids" {
  description = "Private task security group IDs keyed by service name."
  value       = { for name, group in aws_security_group.task : name => group.id }
}
output "service_connect_namespace_arn" {
  description = "C-owned ECS Service Connect namespace ARN, or null while service_connect_enabled is false."
  value       = one(aws_service_discovery_http_namespace.modulo_c[*].arn)
}
