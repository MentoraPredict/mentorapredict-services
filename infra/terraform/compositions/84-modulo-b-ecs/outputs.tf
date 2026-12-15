output "service_arns" {
  value = { for code, service in aws_ecs_service.service : code => service.id }
}
output "task_security_group_ids" {
  value = { for code, group in aws_security_group.tasks : code => group.id }
}
output "peo_target_group_arn" {
  value = aws_lb_target_group.peo.arn
}
