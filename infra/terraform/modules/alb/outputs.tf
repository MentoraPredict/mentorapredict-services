output "security_group_id" { value = aws_security_group.alb.id }
output "arn" { value = aws_lb.this.arn }
output "dns_name" { value = aws_lb.this.dns_name }
output "listener_arn" { value = aws_lb_listener.this.arn }
output "target_group_arns" {
  value      = { for name, group in aws_lb_target_group.service : name => group.arn }
  depends_on = [aws_lb_listener_rule.service]
}
