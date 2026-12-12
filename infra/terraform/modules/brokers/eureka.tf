# Eureka keeps its registry in memory, so it stays on Fargate.

locals {
  eureka_port = 8761
  eureka      = var.eureka == null ? {} : { eureka = var.eureka }
}

resource "aws_lb_target_group" "eureka" {
  for_each             = local.eureka
  name_prefix          = "mp-eur"
  port                 = local.eureka_port
  protocol             = "TCP"
  target_type          = "ip"
  vpc_id               = var.vpc_id
  preserve_client_ip   = false
  deregistration_delay = 30
  health_check {
    protocol = "HTTP"
    path     = "/actuator/health/readiness"
  }
  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_lb_listener" "eureka" {
  for_each          = local.eureka
  load_balancer_arn = aws_lb.this.arn
  port              = local.eureka_port
  protocol          = "TCP"
  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.eureka[each.key].arn
  }
}

resource "aws_security_group" "eureka" {
  for_each    = local.eureka
  name_prefix = "${var.name}-eureka-"
  description = "Eureka server; reachable only from the internal NLB."
  vpc_id      = var.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "nlb_to_eureka" {
  for_each                     = local.eureka
  security_group_id            = aws_security_group.eureka[each.key].id
  referenced_security_group_id = aws_security_group.nlb.id
  ip_protocol                  = "tcp"
  from_port                    = local.eureka_port
  to_port                      = local.eureka_port
}

resource "aws_vpc_security_group_egress_rule" "nlb_to_eureka" {
  for_each                     = local.eureka
  security_group_id            = aws_security_group.nlb.id
  referenced_security_group_id = aws_security_group.eureka[each.key].id
  ip_protocol                  = "tcp"
  from_port                    = local.eureka_port
  to_port                      = local.eureka_port
}

resource "aws_vpc_security_group_egress_rule" "eureka_https" {
  for_each          = local.eureka
  security_group_id = aws_security_group.eureka[each.key].id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
}

resource "aws_cloudwatch_log_group" "eureka" {
  for_each          = local.eureka
  name              = "/ecs/${var.name}/eureka"
  retention_in_days = var.log_retention_days
}

resource "aws_ecs_task_definition" "eureka" {
  for_each                 = local.eureka
  family                   = "${var.name}-eureka"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = tostring(each.value.cpu)
  memory                   = tostring(each.value.memory)
  execution_role_arn       = var.execution_role_arn

  container_definitions = jsonencode([{
    name         = "eureka"
    image        = each.value.image
    essential    = true
    portMappings = [{ containerPort = local.eureka_port, protocol = "tcp" }]
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.eureka[each.key].name
        awslogs-region        = var.region
        awslogs-stream-prefix = "eureka"
      }
    }
  }])
}

resource "aws_ecs_service" "eureka" {
  for_each                          = local.eureka
  name                              = "${var.name}-eureka"
  cluster                           = var.cluster_arn
  task_definition                   = aws_ecs_task_definition.eureka[each.key].arn
  desired_count                     = 1
  launch_type                       = "FARGATE"
  health_check_grace_period_seconds = 180

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  network_configuration {
    subnets          = var.subnet_ids
    security_groups  = [aws_security_group.eureka[each.key].id]
    assign_public_ip = false
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.eureka[each.key].arn
    container_name   = "eureka"
    container_port   = local.eureka_port
  }

  depends_on = [aws_lb_listener.eureka]
}
