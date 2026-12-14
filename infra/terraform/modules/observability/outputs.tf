output "host" {
  description = "Private name of the stack."
  value       = "${aws_service_discovery_service.this.name}.${aws_service_discovery_private_dns_namespace.this.name}"
}
output "collector_endpoint" {
  description = "Where the services send their telemetry (OTLP over HTTP)."
  value       = "http://${aws_service_discovery_service.this.name}.${aws_service_discovery_private_dns_namespace.this.name}:${local.otlp_port}"
}
output "service_name" { value = aws_ecs_service.this.name }
output "log_group_name" { value = aws_cloudwatch_log_group.this.name }
