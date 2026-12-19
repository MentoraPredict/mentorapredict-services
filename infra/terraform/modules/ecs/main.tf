resource "aws_ecs_cluster" "this" {
  name = var.name
}

locals {
  valid_service_connections = {
    for name, connection in var.service_connections : name => connection
    if contains(keys(var.services), connection.source) && contains(keys(var.services), connection.destination)
  }
}

resource "aws_security_group" "tasks" {
  for_each    = var.services
  name_prefix = "${var.name}-${each.key}-"
  description = "ECS task traffic for ${each.key}; only explicitly authorized service connections are allowed."
  vpc_id      = var.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "service" {
  for_each                     = local.valid_service_connections
  security_group_id            = aws_security_group.tasks[each.value.destination].id
  referenced_security_group_id = aws_security_group.tasks[each.value.source].id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}

resource "aws_vpc_security_group_egress_rule" "service" {
  for_each                     = local.valid_service_connections
  security_group_id            = aws_security_group.tasks[each.value.source].id
  referenced_security_group_id = aws_security_group.tasks[each.value.destination].id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}

resource "aws_vpc_security_group_egress_rule" "https" {
  for_each          = var.services
  security_group_id = aws_security_group.tasks[each.key].id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
}

locals {
  cluster_ports = merge([
    for name, service in var.services : { for port in service.cluster_ports : "${name}/${port}" => { service = name, port = port } }
  ]...)
}

resource "aws_vpc_security_group_ingress_rule" "cluster" {
  for_each                     = local.cluster_ports
  security_group_id            = aws_security_group.tasks[each.value.service].id
  referenced_security_group_id = aws_security_group.tasks[each.value.service].id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}

resource "aws_vpc_security_group_egress_rule" "cluster" {
  for_each                     = local.cluster_ports
  security_group_id            = aws_security_group.tasks[each.value.service].id
  referenced_security_group_id = aws_security_group.tasks[each.value.service].id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}

resource "aws_cloudwatch_log_group" "service" {
  for_each          = var.services
  name              = "/ecs/${var.name}/${each.key}"
  retention_in_days = var.log_retention_days
}

resource "aws_ecs_task_definition" "service" {
  for_each                 = var.services
  family                   = "${var.name}-${each.key}"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = tostring(each.value.cpu)
  memory                   = tostring(each.value.memory)
  execution_role_arn       = var.execution_role_arn
  task_role_arn            = each.value.task_role_arn
  container_definitions = jsonencode([merge({
    name      = each.key
    image     = each.value.image
    essential = true
    portMappings = [{
      name          = "service"
      containerPort = each.value.port
      protocol      = "tcp"
      appProtocol   = each.value.protocol
    }]
    environment = [for key, value in each.value.environment : { name = key, value = value }]
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.service[each.key].name
        awslogs-region        = var.region
        awslogs-stream-prefix = each.key
      }
    }
    },
    # ECS reads each value when the task starts. The key is left out when there are no secrets, so
    # existing task definitions do not change.
    { for key in ["secrets"] : key => [for name, reference in each.value.secrets : { name = name, valueFrom = reference }] if length(each.value.secrets) > 0 }
  )])
}

resource "aws_ecs_service" "service" {
  for_each        = var.services
  name            = "${var.service_name_prefix}${each.key}"
  cluster         = aws_ecs_cluster.this.id
  task_definition = aws_ecs_task_definition.service[each.key].arn
  desired_count   = each.value.desired_count
  launch_type     = "FARGATE"
  # Only a service behind a load balancer accepts it.
  health_check_grace_period_seconds = contains(keys(var.target_group_arns), each.key) ? each.value.health_check_grace_seconds : null

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  network_configuration {
    subnets          = var.subnet_ids
    security_groups  = [aws_security_group.tasks[each.key].id]
    assign_public_ip = false
  }

  dynamic "load_balancer" {
    for_each = contains(keys(var.target_group_arns), each.key) ? [var.target_group_arns[each.key]] : []
    content {
      target_group_arn = load_balancer.value
      container_name   = each.key
      container_port   = each.value.port
    }
  }
}
