# The monitoring stack of compose.observability.yml in one Fargate task: its five containers reach
# each other on localhost. Metrics, traces and logs live in the task, so a new task starts empty; the
# logs of the services are also in CloudWatch.

locals {
  otlp_port    = 4318
  grafana_port = 3000

  local_config = "${path.module}/../../../observability"
  dashboards   = "${path.module}/../../../../gitops/observabilidad"

  # The same files as locally, with the names of the containers replaced by localhost. In one task
  # the collector and Tempo cannot both listen on 4317.
  files = merge(
    {
      "otel-collector.yml" = replace(replace(
        file("${local.local_config}/otel-collector.yml"),
        "tempo:4317", "localhost:4319"),
      "http://loki:3100", "http://localhost:3100")
      "tempo.yml" = replace(file("${local.local_config}/tempo.yml"), "0.0.0.0:4317", "127.0.0.1:4319")
      "prometheus.yml" = replace(replace(
        file("${local.local_config}/prometheus.yml"),
        "otel-collector:8889", "localhost:8889"),
      "/etc/prometheus/rules.yml", "/config/rules.yml")
      "rules.yml" = file("${local.local_config}/prometheus-rules.yml")
      "grafana/provisioning/datasources/datasources.yml" = replace(replace(replace(
        file("${local.local_config}/grafana/provisioning/datasources/datasources.yml"),
        "http://prometheus:", "http://localhost:"),
        "http://tempo:", "http://localhost:"),
      "http://loki:", "http://localhost:")
      "grafana/provisioning/dashboards/dashboards.yml" = replace(
        file("${local.local_config}/grafana/provisioning/dashboards/dashboards.yml"),
      "/var/lib/grafana/dashboards", "/config/grafana/dashboards")
    },
    { for path in fileset(local.dashboards, "**/*.json") : "grafana/dashboards/${path}" => file("${local.dashboards}/${path}") },
  )

  # Fargate has no files to mount, so a first container writes them in a volume of the task. Line
  # endings are normalized so that a checkout on Windows does not change the task definition.
  file_variables = { for index, path in sort(keys(local.files)) : "FILE_${index}" => path }
  write_files = join("\n", concat(
    ["set -eu"],
    [for variable, path in local.file_variables : "mkdir -p \"$(dirname '/config/${path}')\" && echo \"$${variable}\" | base64 -d > '/config/${path}'"],
  ))

  containers = {
    collector = {
      image   = var.images.collector
      command = ["--config=/config/otel-collector.yml"]
      environment = {
        TRACE_SAMPLE_PERCENT = tostring(var.trace_sample_percent)
        SLOW_TRACE_MS        = tostring(var.slow_trace_ms)
      }
      secrets = {}
      ports   = [local.otlp_port]
    }
    prometheus = {
      image       = var.images.prometheus
      command     = ["--config.file=/config/prometheus.yml", "--storage.tsdb.path=/prometheus", "--storage.tsdb.retention.time=2d"]
      environment = {}
      secrets     = {}
      ports       = []
    }
    tempo = {
      image       = var.images.tempo
      command     = ["-config.file=/config/tempo.yml"]
      environment = {}
      secrets     = {}
      ports       = []
    }
    loki = {
      image       = var.images.loki
      command     = ["-config.file=/etc/loki/local-config.yaml"]
      environment = {}
      secrets     = {}
      ports       = []
    }
    grafana = {
      image   = var.images.grafana
      command = null
      environment = {
        GF_PATHS_PROVISIONING                 = "/config/grafana/provisioning"
        GF_ANALYTICS_REPORTING_ENABLED        = "false"
        GF_ANALYTICS_CHECK_FOR_UPDATES        = "false"
        GF_ANALYTICS_CHECK_FOR_PLUGIN_UPDATES = "false"
        GF_PLUGINS_PREINSTALL_DISABLED        = "true"
      }
      secrets = { GF_SECURITY_ADMIN_PASSWORD = var.grafana_password_secret_arn }
      ports   = [local.grafana_port]
    }
  }

  logs = {
    logDriver = "awslogs"
    options = {
      awslogs-group         = aws_cloudwatch_log_group.this.name
      awslogs-region        = var.region
      awslogs-stream-prefix = "observability"
    }
  }
}

# --- Network ------------------------------------------------------------------------------------

resource "aws_security_group" "task" {
  name_prefix = "${var.name}-task-"
  description = "Monitoring stack; receives telemetry from the services, Grafana from the bastion"
  vpc_id      = var.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "otlp" {
  for_each                     = var.source_security_group_ids
  security_group_id            = aws_security_group.task.id
  referenced_security_group_id = each.value
  ip_protocol                  = "tcp"
  from_port                    = local.otlp_port
  to_port                      = local.otlp_port
}

resource "aws_vpc_security_group_egress_rule" "otlp" {
  for_each                     = var.source_security_group_ids
  security_group_id            = each.value
  referenced_security_group_id = aws_security_group.task.id
  ip_protocol                  = "tcp"
  from_port                    = local.otlp_port
  to_port                      = local.otlp_port
}

resource "aws_vpc_security_group_ingress_rule" "grafana" {
  security_group_id            = aws_security_group.task.id
  referenced_security_group_id = var.bastion_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = local.grafana_port
  to_port                      = local.grafana_port
}

resource "aws_vpc_security_group_egress_rule" "bastion_to_grafana" {
  security_group_id            = var.bastion_security_group_id
  referenced_security_group_id = aws_security_group.task.id
  ip_protocol                  = "tcp"
  from_port                    = local.grafana_port
  to_port                      = local.grafana_port
}

# Image registries, CloudWatch Logs and Secrets Manager, through NAT.
resource "aws_vpc_security_group_egress_rule" "https" {
  security_group_id = aws_security_group.task.id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
}

# --- Name ---------------------------------------------------------------------------------------

resource "aws_service_discovery_private_dns_namespace" "this" {
  name = "${var.name}.internal"
  vpc  = var.vpc_id
}

resource "aws_service_discovery_service" "this" {
  name = "observability"
  dns_config {
    namespace_id   = aws_service_discovery_private_dns_namespace.this.id
    routing_policy = "MULTIVALUE"
    dns_records {
      type = "A"
      ttl  = 10
    }
  }
  health_check_custom_config {}
}

# --- ECS on Fargate -----------------------------------------------------------------------------

resource "aws_cloudwatch_log_group" "this" {
  name              = "/ecs/${var.name}"
  retention_in_days = var.log_retention_days
}

resource "aws_ecs_task_definition" "this" {
  family                   = var.name
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = tostring(var.cpu)
  memory                   = tostring(var.memory)
  execution_role_arn       = var.execution_role_arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  volume {
    name = "config"
  }

  container_definitions = jsonencode(concat(
    [{
      name             = "config"
      image            = var.images.grafana # it has a shell and base64
      essential        = false
      user             = "0"
      entryPoint       = ["sh", "-c"]
      command          = [local.write_files]
      environment      = [for variable, path in local.file_variables : { name = variable, value = base64encode(replace(local.files[path], "\r\n", "\n")) }]
      mountPoints      = [{ sourceVolume = "config", containerPath = "/config", readOnly = false }]
      logConfiguration = local.logs
    }],
    [for name, container in local.containers : merge(
      {
        name             = name
        image            = container.image
        essential        = true
        environment      = [for key, value in container.environment : { name = key, value = value }]
        secrets          = [for key, value in container.secrets : { name = key, valueFrom = value }]
        portMappings     = [for port in container.ports : { containerPort = port, protocol = "tcp" }]
        dependsOn        = [{ containerName = "config", condition = "SUCCESS" }]
        mountPoints      = [{ sourceVolume = "config", containerPath = "/config", readOnly = true }]
        logConfiguration = local.logs
      },
      # Grafana keeps the command of its image.
      { for key in ["command"] : key => container.command if container.command != null },
    )],
  ))
}

resource "aws_ecs_service" "this" {
  name            = var.name
  cluster         = var.cluster_arn
  task_definition = aws_ecs_task_definition.this.arn
  desired_count   = var.desired_count
  launch_type     = "FARGATE"

  deployment_minimum_healthy_percent = 0
  deployment_maximum_percent         = 100

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  network_configuration {
    subnets          = var.subnet_ids
    security_groups  = [aws_security_group.task.id]
    assign_public_ip = false
  }

  service_registries {
    registry_arn = aws_service_discovery_service.this.arn
  }

  depends_on = [aws_vpc_security_group_egress_rule.https]
}
