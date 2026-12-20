output "ecs_service_arns" {
  description = "Module C ECS service ARNs keyed by service name."
  value       = module.ecs.service_arns
}
output "ecs_service_names" {
  description = "Names of the Module C ECS services keyed by service name."
  value = {
    for code, service in local.enabled_catalog :
    service.name => format("%s-%s", module.tags.name_prefix, service.name)
  }
}
output "alb_target_group_arns" {
  description = "Target groups of the shared internal ALB that route to Module C."
  value       = local.aul_target_groups
}
output "task_definition_arns" {
  description = "Module C Fargate task definition ARNs keyed by service name."
  value       = module.ecs.task_definition_arns
}
output "task_role_arns" {
  description = "ECS task role ARNs reused from 80-modulo-c, keyed by service name."
  value       = module.ecs.task_role_arns
}
output "task_security_group_ids" {
  description = "C-owned private task security group IDs keyed by service name."
  value       = module.ecs.task_security_group_ids
}
output "service_connect_namespace_arn" {
  description = "C-owned ECS Service Connect namespace; null when Service Connect is disabled."
  value       = module.ecs.service_connect_namespace_arn
}
