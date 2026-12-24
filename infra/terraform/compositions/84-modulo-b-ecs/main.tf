provider "aws" {
  region = var.region
}
module "catalog" {
  source = "../../modules/modulo-b-catalog"
}

locals {
  services = {
    for code, service in module.catalog.services : code => {
      name      = service.name
      port      = service.port
      image     = var.image_uris[code]
      task_role = var.service_configuration[code].task_role_arn
      # PEO checks each request with a token against the state that identity-service keeps in Valkey.
      secrets = merge(var.service_configuration[code].secrets, code == "PEO" ? {
        PEO_AUTHORIZATION_VALKEY_URL = "${var.authorization_valkey_secret_arn}:url::"
      } : {})
      environment = merge(var.service_configuration[code].environment, service.environment, {
        DB_URL = format("jdbc:postgresql://%s:%d/%s?sslmode=verify-full&sslrootcert=%s", var.database_host, var.database_port, service.database_name, var.database_ca_path)
        }, code == "PEO" ? {
        OIDC_ISSUER_URI      = var.oidc_issuer_uri
        OIDC_JWK_SET_URI     = var.oidc_jwk_set_uri
        MENTORA_API_AUDIENCE = var.oidc_audience
      } : {})
    }
  }
}

resource "aws_security_group" "tasks" {
  for_each    = local.services
  name_prefix = "${var.name_prefix}-${lower(each.key)}-"
  description = "Module B task ${each.key}"
  vpc_id      = var.vpc_id
}
resource "aws_vpc_security_group_egress_rule" "dns_udp" {
  for_each          = local.services
  security_group_id = aws_security_group.tasks[each.key].id
  cidr_ipv4         = var.vpc_cidr_block
  ip_protocol       = "udp"
  from_port         = 53
  to_port           = 53
}
resource "aws_vpc_security_group_egress_rule" "dns_tcp" {
  for_each          = local.services
  security_group_id = aws_security_group.tasks[each.key].id
  cidr_ipv4         = var.vpc_cidr_block
  ip_protocol       = "tcp"
  from_port         = 53
  to_port           = 53
}
resource "aws_vpc_security_group_egress_rule" "https" {
  for_each          = local.services
  security_group_id = aws_security_group.tasks[each.key].id
  cidr_ipv4         = var.https_egress_cidr
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
}
resource "aws_vpc_security_group_egress_rule" "database" {
  for_each                     = local.services
  security_group_id            = aws_security_group.tasks[each.key].id
  referenced_security_group_id = var.database_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = var.database_port
  to_port                      = var.database_port
}
resource "aws_vpc_security_group_ingress_rule" "database" {
  for_each                     = local.services
  security_group_id            = var.database_security_group_id
  referenced_security_group_id = aws_security_group.tasks[each.key].id
  ip_protocol                  = "tcp"
  from_port                    = var.database_port
  to_port                      = var.database_port
}
resource "aws_vpc_security_group_ingress_rule" "peo" {
  security_group_id            = aws_security_group.tasks["PEO"].id
  referenced_security_group_id = var.alb_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = 8080
  to_port                      = 8080
}
resource "aws_vpc_security_group_egress_rule" "alb_peo" {
  security_group_id            = var.alb_security_group_id
  referenced_security_group_id = aws_security_group.tasks["PEO"].id
  ip_protocol                  = "tcp"
  from_port                    = 8080
  to_port                      = 8080
}
resource "aws_vpc_security_group_egress_rule" "authorization_valkey" {
  security_group_id            = aws_security_group.tasks["PEO"].id
  referenced_security_group_id = var.authorization_valkey_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = 6379
  to_port                      = 6379
}
resource "aws_vpc_security_group_ingress_rule" "authorization_valkey" {
  security_group_id            = var.authorization_valkey_security_group_id
  referenced_security_group_id = aws_security_group.tasks["PEO"].id
  ip_protocol                  = "tcp"
  from_port                    = 6379
  to_port                      = 6379
}
resource "aws_lb_target_group" "peo" {
  name_prefix = "mp-peo"
  port        = 8080
  protocol    = "HTTP"
  target_type = "ip"
  vpc_id      = var.vpc_id
  health_check {
    path    = module.catalog.services.PEO.health_check_path
    matcher = "200"
  }
  lifecycle { create_before_destroy = true }
}
resource "aws_lb_listener_rule" "peo" {
  listener_arn = var.alb_listener_arn
  priority     = var.peo_listener_priority
  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.peo.arn
  }
  condition {
    path_pattern { values = ["/v1/personas", "/v1/personas/*"] }
  }
}
resource "aws_cloudwatch_log_group" "service" {
  for_each          = local.services
  name              = "/ecs/${var.name_prefix}/modulo-b/${each.value.name}"
  retention_in_days = 30
}
resource "aws_ecs_task_definition" "service" {
  for_each                 = local.services
  family                   = "${var.name_prefix}-${each.value.name}"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = "512"
  memory                   = "1024"
  execution_role_arn       = var.execution_role_arns[each.key]
  task_role_arn            = each.value.task_role
  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }
  container_definitions = jsonencode([{
    name         = each.value.name
    image        = each.value.image
    essential    = true
    portMappings = [{ containerPort = each.value.port, protocol = "tcp" }]
    environment  = [for name, value in each.value.environment : { name = name, value = value }]
    secrets      = [for name, value in each.value.secrets : { name = name, valueFrom = value }]
    healthCheck = {
      command     = ["CMD-SHELL", "bash -ec 'exec 3<>/dev/tcp/127.0.0.1/8080; printf \"GET /actuator/health/readiness HTTP/1.0\\r\\n\\r\\n\" >&3; read -r status <&3; [[ \"$status\" == *\" 200 \"* ]]'"]
      interval    = 30
      timeout     = 5
      retries     = 3
      startPeriod = 120
    }
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.service[each.key].name
        awslogs-region        = var.region
        awslogs-stream-prefix = "ecs"
      }
    }
  }])
}
resource "aws_ecs_service" "service" {
  for_each                          = local.services
  name                              = "${var.name_prefix}-${each.value.name}"
  cluster                           = var.cluster_arn
  task_definition                   = aws_ecs_task_definition.service[each.key].arn
  launch_type                       = "FARGATE"
  desired_count                     = 1
  health_check_grace_period_seconds = each.key == "PEO" ? module.catalog.services.PEO.health_grace_seconds : null
  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }
  network_configuration {
    subnets          = var.private_subnet_ids
    security_groups  = [aws_security_group.tasks[each.key].id]
    assign_public_ip = false
  }
  dynamic "load_balancer" {
    for_each = each.key == "PEO" ? [1] : []
    content {
      target_group_arn = aws_lb_target_group.peo.arn
      container_name   = each.value.name
      container_port   = 8080
    }
  }
  depends_on = [aws_lb_listener_rule.peo]
}
