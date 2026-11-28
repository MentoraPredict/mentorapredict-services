output "cluster_name" {
  value = aws_ecs_cluster.this.name
}

output "task_security_group_id" {
  value = aws_security_group.tasks.id
}

output "services" {
  value = { for name, service in aws_ecs_service.service : name => {
    name           = service.name
    container_name = name
    container_port = var.services[name].port
    }
  }
}
