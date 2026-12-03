locals {
  cluster_name = element(split("/", var.cluster_arn), 1)

  # One node per broker. Only what is known before apply goes here: it is used in for_each.
  nodes = {
    kafka = {
      image         = var.kafka.image
      instance_type = var.kafka.instance_type
      memory        = var.kafka.memory
      volume_size   = var.kafka.data_volume_size
      subnet_id     = var.subnet_ids[0]
      port          = 9092
      data_path     = "/var/lib/kafka/data"
      data_owner    = "1000:1000"
      user          = null
      health_check  = "/opt/kafka/bin/kafka-broker-api-versions.sh --bootstrap-server localhost:29092 > /dev/null 2>&1"
    }
    rabbitmq = {
      image         = var.rabbitmq.image
      instance_type = var.rabbitmq.instance_type
      memory        = var.rabbitmq.memory
      volume_size   = var.rabbitmq.data_volume_size
      subnet_id     = var.subnet_ids[1]
      port          = 5672
      data_path     = "/var/lib/rabbitmq"
      data_owner    = "100:101"
      # As root, a health check that runs before the server creates its cookie leaves it unreadable.
      user         = "100:101"
      health_check = "rabbitmq-diagnostics -q check_port_connectivity"
    }
  }

  environment = {
    kafka = {
      CLUSTER_ID          = "5L6g3nShT-eMCtK--X86sw"
      KAFKA_NODE_ID       = "1"
      KAFKA_PROCESS_ROLES = "broker,controller"
      # The broker talks to itself on localhost: only clients go through the load balancer.
      KAFKA_LISTENERS                                = "CLIENT://:9092,INTERNAL://localhost:29092,CONTROLLER://localhost:9093"
      KAFKA_ADVERTISED_LISTENERS                     = "CLIENT://${aws_lb.this.dns_name}:9092,INTERNAL://localhost:29092"
      KAFKA_LISTENER_SECURITY_PROTOCOL_MAP           = "CLIENT:PLAINTEXT,INTERNAL:PLAINTEXT,CONTROLLER:PLAINTEXT"
      KAFKA_INTER_BROKER_LISTENER_NAME               = "INTERNAL"
      KAFKA_CONTROLLER_LISTENER_NAMES                = "CONTROLLER"
      KAFKA_CONTROLLER_QUORUM_VOTERS                 = "1@localhost:9093"
      KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR         = "1"
      KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR = "1"
      KAFKA_TRANSACTION_STATE_LOG_MIN_ISR            = "1"
      KAFKA_LOG_DIRS                                 = "/var/lib/kafka/data"
    }
    # The data directory is named after the node: a fixed name keeps it on a new instance.
    rabbitmq = {
      RABBITMQ_NODENAME = "rabbit@localhost"
    }
  }

  secrets = {
    kafka = {}
    rabbitmq = var.rabbitmq.user_secret_arn == null ? {} : {
      RABBITMQ_DEFAULT_USER = var.rabbitmq.user_secret_arn
      RABBITMQ_DEFAULT_PASS = var.rabbitmq.password_secret_arn
    }
  }

  published_ports = merge(
    { for name, node in local.nodes : name => node.port },
    var.eureka == null ? {} : { eureka = local.eureka_port }
  )

  client_connections = {
    for pair in setproduct(keys(var.client_security_group_ids), keys(local.published_ports)) :
    "${pair[0]}-${pair[1]}" => { client = pair[0], service = pair[1] }
  }
}

data "aws_ssm_parameter" "ecs_ami" {
  name = "/aws/service/ecs/optimized-ami/amazon-linux-2023/recommended/image_id"
}

data "aws_subnet" "node" {
  for_each = local.nodes
  id       = each.value.subnet_id
}

# Network load balancer: the only way in to the brokers and Eureka.

resource "aws_security_group" "nlb" {
  name_prefix = "${var.name}-nlb-"
  description = "Internal NLB; only the allowed services can connect."
  vpc_id      = var.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "clients_to_nlb" {
  for_each                     = local.client_connections
  security_group_id            = aws_security_group.nlb.id
  referenced_security_group_id = var.client_security_group_ids[each.value.client]
  ip_protocol                  = "tcp"
  from_port                    = local.published_ports[each.value.service]
  to_port                      = local.published_ports[each.value.service]
}

resource "aws_vpc_security_group_egress_rule" "clients_to_nlb" {
  for_each                     = local.client_connections
  security_group_id            = var.client_security_group_ids[each.value.client]
  referenced_security_group_id = aws_security_group.nlb.id
  ip_protocol                  = "tcp"
  from_port                    = local.published_ports[each.value.service]
  to_port                      = local.published_ports[each.value.service]
}

resource "aws_lb" "this" {
  name_prefix                      = "mp-nlb"
  internal                         = true
  load_balancer_type               = "network"
  security_groups                  = [aws_security_group.nlb.id]
  subnets                          = var.subnet_ids
  enable_cross_zone_load_balancing = true
}

resource "aws_lb_target_group" "node" {
  for_each             = local.nodes
  name_prefix          = "mp-brk"
  port                 = each.value.port
  protocol             = "TCP"
  target_type          = "instance"
  vpc_id               = var.vpc_id
  preserve_client_ip   = false
  deregistration_delay = 30
  health_check {
    protocol = "TCP"
  }
  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_lb_listener" "node" {
  for_each          = local.nodes
  load_balancer_arn = aws_lb.this.arn
  port              = each.value.port
  protocol          = "TCP"
  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.node[each.key].arn
  }
}

resource "aws_lb_target_group_attachment" "node" {
  for_each         = local.nodes
  target_group_arn = aws_lb_target_group.node[each.key].arn
  target_id        = aws_instance.node[each.key].id
  port             = each.value.port
}

# One EC2 instance and one data volume per broker.

resource "aws_security_group" "node" {
  for_each    = local.nodes
  name_prefix = "${var.name}-${each.key}-"
  description = "${each.key} node; reachable only from the internal NLB."
  vpc_id      = var.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "nlb_to_node" {
  for_each                     = local.nodes
  security_group_id            = aws_security_group.node[each.key].id
  referenced_security_group_id = aws_security_group.nlb.id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}

resource "aws_vpc_security_group_egress_rule" "nlb_to_node" {
  for_each                     = local.nodes
  security_group_id            = aws_security_group.nlb.id
  referenced_security_group_id = aws_security_group.node[each.key].id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}

# ECS, Session Manager, logs, packages and the public images are all reached over HTTPS.
resource "aws_vpc_security_group_egress_rule" "node_https" {
  for_each          = local.nodes
  security_group_id = aws_security_group.node[each.key].id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
}

# Separate from the instance, so the data survives when the instance is replaced.
resource "aws_ebs_volume" "data" {
  for_each          = local.nodes
  availability_zone = data.aws_subnet.node[each.key].availability_zone
  size              = each.value.volume_size
  type              = "gp3"
  encrypted         = true
  tags              = { Name = "${var.name}-${each.key}-data" }
}

resource "aws_instance" "node" {
  for_each                    = local.nodes
  ami                         = nonsensitive(data.aws_ssm_parameter.ecs_ami.value)
  instance_type               = each.value.instance_type
  subnet_id                   = each.value.subnet_id
  vpc_security_group_ids      = [aws_security_group.node[each.key].id]
  associate_public_ip_address = false
  iam_instance_profile        = var.instance_profile_name
  user_data_replace_on_change = true

  user_data = templatefile("${path.module}/user_data.sh.tftpl", {
    volume_serial  = replace(aws_ebs_volume.data[each.key].id, "-", "")
    data_owner     = each.value.data_owner
    cluster_name   = local.cluster_name
    node_attribute = "${var.name}-${each.key}"
  })

  metadata_options {
    http_tokens = "required"
  }

  root_block_device {
    encrypted = true
  }

  tags = { Name = "${var.name}-${each.key}" }

  # A newer recommended image must not replace a running broker.
  lifecycle {
    ignore_changes = [ami]
  }

  depends_on = [aws_vpc_security_group_egress_rule.node_https]
}

resource "aws_volume_attachment" "data" {
  for_each                       = local.nodes
  device_name                    = "/dev/sdf"
  volume_id                      = aws_ebs_volume.data[each.key].id
  instance_id                    = aws_instance.node[each.key].id
  stop_instance_before_detaching = true
}

resource "aws_cloudwatch_log_group" "node" {
  for_each          = local.nodes
  name              = "/ecs/${var.name}/${each.key}"
  retention_in_days = var.log_retention_days
}

resource "aws_ecs_task_definition" "node" {
  for_each                 = local.nodes
  family                   = "${var.name}-${each.key}"
  requires_compatibilities = ["EC2"]
  network_mode             = "host"
  execution_role_arn       = var.execution_role_arn

  volume {
    name      = "data"
    host_path = "/mnt/data/store"
  }

  container_definitions = jsonencode([merge({
    name         = each.key
    image        = each.value.image
    essential    = true
    memory       = each.value.memory
    stopTimeout  = 120
    environment  = [for key, value in local.environment[each.key] : { name = key, value = value }]
    portMappings = [{ containerPort = each.value.port, hostPort = each.value.port, protocol = "tcp" }]
    mountPoints  = [{ sourceVolume = "data", containerPath = each.value.data_path }]
    healthCheck = {
      command     = ["CMD-SHELL", each.value.health_check]
      interval    = 30
      timeout     = 30
      retries     = 5
      startPeriod = 120
    }
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.node[each.key].name
        awslogs-region        = var.region
        awslogs-stream-prefix = each.key
      }
    }
    },
    { for key in ["user"] : key => each.value.user if each.value.user != null },
    { for key in ["secrets"] : key => [for name, reference in local.secrets[each.key] : { name = name, valueFrom = reference }] if length(local.secrets[each.key]) > 0 }
  )])
}

resource "aws_ecs_service" "node" {
  for_each        = local.nodes
  name            = "${var.name}-${each.key}"
  cluster         = var.cluster_arn
  task_definition = aws_ecs_task_definition.node[each.key].arn
  desired_count   = 1
  launch_type     = "EC2"

  # Stop the old task before starting the new one: both would use the same disk and ports.
  deployment_minimum_healthy_percent = 0
  deployment_maximum_percent         = 100

  placement_constraints {
    type       = "memberOf"
    expression = "attribute:mentora.node == ${var.name}-${each.key}"
  }

  depends_on = [aws_volume_attachment.data]
}
