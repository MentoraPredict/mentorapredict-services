output "cluster_name" { value = module.ecs.cluster_name }
output "task_security_group_ids" { value = module.ecs.task_security_group_ids }
output "task_definition_arns" { value = module.ecs.task_definition_arns }
output "services" { value = module.ecs.services }
output "alb" {
  value = var.alb == null ? null : {
    arn               = module.alb[0].arn
    dns_name          = module.alb[0].dns_name
    listener_arn      = module.alb[0].listener_arn
    security_group_id = module.alb[0].security_group_id
    target_group_arns = module.alb[0].target_group_arns
  }
}
