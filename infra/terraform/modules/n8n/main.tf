locals {
  port          = 5678
  db_name       = "n8n"
  db_username   = "n8n"
  rabbitmq_port = 5672
}

# --- Network ------------------------------------------------------------------------------------

resource "aws_security_group" "task" {
  name_prefix = "${var.name}-task-"
  description = "n8n task; the editor is reachable only from the SSM bastion"
  vpc_id      = var.vpc_id
}

resource "aws_security_group" "database" {
  name_prefix = "${var.name}-db-"
  description = "n8n database; reachable only from the n8n task"
  vpc_id      = var.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "editor_from_bastion" {
  security_group_id            = aws_security_group.task.id
  referenced_security_group_id = var.bastion_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = local.port
  to_port                      = local.port
}

resource "aws_vpc_security_group_egress_rule" "bastion_to_editor" {
  security_group_id            = var.bastion_security_group_id
  referenced_security_group_id = aws_security_group.task.id
  ip_protocol                  = "tcp"
  from_port                    = local.port
  to_port                      = local.port
}

# Image registry, CloudWatch Logs and Secrets Manager, through NAT. The destinations are not
# restricted.
resource "aws_vpc_security_group_egress_rule" "https" {
  security_group_id = aws_security_group.task.id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
}

# RabbitMQ, the only broker the flows use. The security group is the one of the internal load
# balancer of 62-brokers; without it n8n starts with no access to any broker.
resource "aws_vpc_security_group_egress_rule" "rabbitmq" {
  count                        = var.broker_security_group_id == null ? 0 : 1
  security_group_id            = aws_security_group.task.id
  referenced_security_group_id = var.broker_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = local.rabbitmq_port
  to_port                      = local.rabbitmq_port
}

resource "aws_vpc_security_group_ingress_rule" "rabbitmq" {
  count                        = var.broker_security_group_id == null ? 0 : 1
  security_group_id            = var.broker_security_group_id
  referenced_security_group_id = aws_security_group.task.id
  ip_protocol                  = "tcp"
  from_port                    = local.rabbitmq_port
  to_port                      = local.rabbitmq_port
}

resource "aws_vpc_security_group_egress_rule" "database" {
  security_group_id            = aws_security_group.task.id
  referenced_security_group_id = aws_security_group.database.id
  ip_protocol                  = "tcp"
  from_port                    = 5432
  to_port                      = 5432
}

resource "aws_vpc_security_group_ingress_rule" "database" {
  security_group_id            = aws_security_group.database.id
  referenced_security_group_id = aws_security_group.task.id
  ip_protocol                  = "tcp"
  from_port                    = 5432
  to_port                      = 5432
}

# --- Database -----------------------------------------------------------------------------------

# Ephemeral and write-only: the password reaches RDS without being stored in the plan or the state.
ephemeral "aws_secretsmanager_secret_version" "db_password" {
  secret_id = var.secret_arns.db_password
}

resource "aws_db_subnet_group" "this" {
  name       = "${var.name}-db"
  subnet_ids = var.data_subnet_ids
}

resource "aws_db_instance" "this" {
  identifier     = "${var.name}-db"
  engine         = "postgres"
  engine_version = "17"
  instance_class = var.db_instance_class

  allocated_storage = 20
  storage_type      = "gp3"
  storage_encrypted = true

  # A restored database keeps the name and the user of its backup.
  db_name             = var.db_snapshot_identifier == null ? local.db_name : null
  snapshot_identifier = var.db_snapshot_identifier
  # The instance is dedicated to n8n, so n8n connects with its only user.
  username            = var.db_snapshot_identifier == null ? local.db_username : null
  password_wo         = ephemeral.aws_secretsmanager_secret_version.db_password.secret_string
  password_wo_version = var.db_password_version

  db_subnet_group_name   = aws_db_subnet_group.this.name
  vpc_security_group_ids = [aws_security_group.database.id]
  publicly_accessible    = false
  multi_az               = false

  backup_retention_period   = var.db_backup_retention_days
  deletion_protection       = var.db_deletion_protection
  skip_final_snapshot       = false
  final_snapshot_identifier = "${var.name}-db-final"

  # Changing it would replace the database.
  lifecycle {
    ignore_changes = [snapshot_identifier]
  }
}

# --- ECS on Fargate -----------------------------------------------------------------------------

resource "aws_cloudwatch_log_group" "this" {
  name              = "/ecs/${var.name}"
  retention_in_days = var.log_retention_days
}

locals {
  environment = {
    N8N_PORT                    = tostring(local.port)
    N8N_PROTOCOL                = "http"
    N8N_HOST                    = "localhost"
    N8N_SECURE_COOKIE           = "false" # HTTP over the SSM tunnel
    N8N_DIAGNOSTICS_ENABLED     = "false"
    N8N_PERSONALIZATION_ENABLED = "false"
    # Keeps workflows from reading the variables of the task, secrets included.
    N8N_BLOCK_ENV_ACCESS_IN_NODE = "true"
    # Execution data keeps what each workflow receives, so it is deleted after seven days.
    EXECUTIONS_DATA_PRUNE   = "true"
    EXECUTIONS_DATA_MAX_AGE = "168"

    DB_TYPE                               = "postgresdb"
    DB_POSTGRESDB_HOST                    = aws_db_instance.this.address
    DB_POSTGRESDB_PORT                    = "5432"
    DB_POSTGRESDB_DATABASE                = local.db_name
    DB_POSTGRESDB_USER                    = local.db_username
    DB_POSTGRESDB_SSL_ENABLED             = "true"
    DB_POSTGRESDB_SSL_REJECT_UNAUTHORIZED = "true"
    DB_POSTGRESDB_SSL_CA                  = var.db_ca_certificate
  }

  secrets = {
    N8N_ENCRYPTION_KEY     = var.secret_arns.encryption_key
    DB_POSTGRESDB_PASSWORD = var.secret_arns.db_password
  }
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

  # No volume: workflows and credentials live in PostgreSQL, and the encryption key is a secret.
  container_definitions = jsonencode([{
    name         = "n8n"
    image        = var.image
    essential    = true
    portMappings = [{ containerPort = local.port, protocol = "tcp" }]
    environment  = [for key, value in local.environment : { name = key, value = value }]
    secrets      = [for key, value in local.secrets : { name = key, valueFrom = value }]
    healthCheck = {
      command     = ["CMD-SHELL", "wget -q -O /dev/null http://localhost:${local.port}/healthz || exit 1"]
      interval    = 30
      timeout     = 5
      retries     = 3
      startPeriod = 180
    }
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.this.name
        awslogs-region        = var.region
        awslogs-stream-prefix = "n8n"
      }
    }
  }])
}

resource "aws_ecs_service" "this" {
  name            = var.name
  cluster         = var.cluster_arn
  task_definition = aws_ecs_task_definition.this.arn
  desired_count   = var.desired_count
  launch_type     = "FARGATE"

  # Stops the old task before starting the new one, so two instances never run at the same time.
  deployment_minimum_healthy_percent = 0
  deployment_maximum_percent         = 100

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  network_configuration {
    subnets          = var.application_subnet_ids
    security_groups  = [aws_security_group.task.id]
    assign_public_ip = false
  }

  depends_on = [
    aws_vpc_security_group_egress_rule.https,
    aws_vpc_security_group_egress_rule.database,
    aws_vpc_security_group_egress_rule.rabbitmq,
    aws_vpc_security_group_ingress_rule.rabbitmq,
    aws_vpc_security_group_ingress_rule.database,
  ]
}
