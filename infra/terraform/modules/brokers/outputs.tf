output "nlb_dns_name" {
  value = aws_lb.this.dns_name
}

output "nlb_security_group_id" {
  value = aws_security_group.nlb.id
}

output "kafka_bootstrap_servers" {
  value = "${aws_lb.this.dns_name}:${local.nodes.kafka.port}"
}

output "rabbitmq_address" {
  value = "${aws_lb.this.dns_name}:${local.nodes.rabbitmq.port}"
}

output "eureka_url" {
  value = var.eureka == null ? null : "http://${aws_lb.this.dns_name}:${local.eureka_port}/eureka/"
}

output "instance_ids" {
  description = "EC2 instance of each broker, for Session Manager."
  value       = { for name, instance in aws_instance.node : name => instance.id }
}

output "data_volume_ids" {
  value = { for name, volume in aws_ebs_volume.data : name => volume.id }
}
