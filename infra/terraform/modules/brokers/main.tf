locals {
  cluster_name = element(split("/", var.cluster_arn), 1)

  # What every node of one broker has in common. Only what is known before apply goes here and in
  # nodes: both are used in for_each.
  brokers = {
    kafka = {
      count         = var.kafka.nodes
      first_zone    = 0
      image         = var.kafka.image
      instance_type = var.kafka.instance_type
      memory        = var.kafka.memory
      volume_size   = var.kafka.data_volume_size
      port          = 9092
      cluster_ports = [9093, 29092] # controllers and replication
      data_path     = "/var/lib/kafka/data"
      data_owner    = "1000:1000"
      user          = null
      # The tool that asks for the API versions contacts every broker, so in a cluster a node
      # would look broken whenever another one is down.
      health_check = var.kafka.nodes > 1 ? "nc -z localhost 29092" : "/opt/kafka/bin/kafka-broker-api-versions.sh --bootstrap-server localhost:29092 > /dev/null 2>&1"
    }
    rabbitmq = {
      count         = var.rabbitmq.nodes
      first_zone    = 1
      image         = var.rabbitmq.image
      instance_type = var.rabbitmq.instance_type
      memory        = var.rabbitmq.memory
      volume_size   = var.rabbitmq.data_volume_size
      port          = 5672
      cluster_ports = [4369, 25672] # node discovery and replication
      data_path     = "/var/lib/rabbitmq"
      data_owner    = "100:101"
      # As root, a health check that runs before the server creates its cookie leaves it unreadable.
      user         = "100:101"
      health_check = "rabbitmq-diagnostics -q check_port_connectivity"
    }
  }

  # One entry per instance. The first node of a broker is named after it, so that going from one
  # node to three adds nodes instead of replacing the one that exists.
  nodes = merge([
    for broker, settings in local.brokers : {
      for index in range(settings.count) :
      (index == 0 ? broker : "${broker}-${index + 1}") => merge(settings, {
        broker = broker
        id     = index + 1
        host   = "${broker}-${index + 1}"
        # With fewer zones than nodes, the extra node goes to the first zone, so that both brokers
        # have their majority there and losing any other zone stops neither.
        subnet_id = var.subnet_ids[index < length(var.subnet_ids) ? (settings.first_zone + index) % length(var.subnet_ids) : 0]
      })
    }
  ]...)

  clusters = { for broker, settings in local.brokers : broker => settings if settings.count > 1 }

  cluster_rules = merge([
    for broker, settings in local.clusters : {
      for port in settings.cluster_ports : "${broker}-${port}" => { broker = broker, port = port }
    }
  ]...)

  # A Kafka client connects to the broker that leads each partition, so every broker needs a port of
  # its own on the load balancer. 9092 stays as the address to start from.
  kafka_broker_ports = { for key, node in local.nodes : key => 9100 + node.id if node.broker == "kafka" && node.count > 1 }

  # The nodes of a broker find each other by name; the names follow their private addresses.
  peers = {
    for broker, settings in local.clusters : broker => [
      for key, node in local.nodes :
      { hostname = node.host, ipAddress = aws_instance.node[key].private_ip } if node.broker == broker
    ]
  }

  environment = {
    for key, node in local.nodes : key => node.broker == "kafka" ? merge(
      {
        CLUSTER_ID          = "5L6g3nShT-eMCtK--X86sw"
        KAFKA_NODE_ID       = tostring(node.id)
        KAFKA_PROCESS_ROLES = "broker,controller"
        # A single node talks to itself on localhost: only clients go through the load balancer.
        KAFKA_LISTENERS                                = node.count > 1 ? "CLIENT://:9092,INTERNAL://:29092,CONTROLLER://:9093" : "CLIENT://:9092,INTERNAL://localhost:29092,CONTROLLER://localhost:9093"
        KAFKA_ADVERTISED_LISTENERS                     = node.count > 1 ? "CLIENT://${aws_lb.this.dns_name}:${9100 + node.id},INTERNAL://${node.host}:29092" : "CLIENT://${aws_lb.this.dns_name}:9092,INTERNAL://localhost:29092"
        KAFKA_LISTENER_SECURITY_PROTOCOL_MAP           = "CLIENT:PLAINTEXT,INTERNAL:PLAINTEXT,CONTROLLER:PLAINTEXT"
        KAFKA_INTER_BROKER_LISTENER_NAME               = "INTERNAL"
        KAFKA_CONTROLLER_LISTENER_NAMES                = "CONTROLLER"
        KAFKA_CONTROLLER_QUORUM_VOTERS                 = node.count > 1 ? join(",", [for id in range(1, node.count + 1) : "${id}@kafka-${id}:9093"]) : "1@localhost:9093"
        KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR         = tostring(node.count)
        KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR = tostring(node.count)
        KAFKA_TRANSACTION_STATE_LOG_MIN_ISR            = node.count > 1 ? "2" : "1"
        KAFKA_LOG_DIRS                                 = "/var/lib/kafka/data"
      },
      # A message is confirmed once two nodes have it, so one node can be lost.
      { for name, value in {
        KAFKA_DEFAULT_REPLICATION_FACTOR = tostring(node.count)
        KAFKA_MIN_INSYNC_REPLICAS        = "2"
        KAFKA_BROKER_RACK                = data.aws_subnet.node[key].availability_zone
      } : name => value if node.count > 1 }
      ) : {
      # The data directory is named after the node: a fixed name keeps it on a new instance.
      RABBITMQ_NODENAME = node.count > 1 ? "rabbit@${node.host}" : "rabbit@localhost"
    }
  }

  secrets = {
    kafka = {}
    rabbitmq = merge(
      var.rabbitmq.user_secret_arn == null ? {} : {
        RABBITMQ_DEFAULT_USER = var.rabbitmq.user_secret_arn
        RABBITMQ_DEFAULT_PASS = var.rabbitmq.password_secret_arn
      },
      var.rabbitmq.nodes > 1 ? { MENTORA_ERLANG_COOKIE = var.rabbitmq.cookie_secret_arn } : {}
    )
  }

  # The official image takes neither the shared cookie nor the list of nodes from its environment.
  rabbitmq_cluster_start = join("\n", concat(
    [
      "set -e",
      "umask 077",
      "rm -f /var/lib/rabbitmq/.erlang.cookie",
      "printf %s \"$MENTORA_ERLANG_COOKIE\" > /var/lib/rabbitmq/.erlang.cookie",
      "chmod 400 /var/lib/rabbitmq/.erlang.cookie",
      "cat > /etc/rabbitmq/conf.d/20-cluster.conf <<'END'",
      "cluster_formation.peer_discovery_backend = classic_config",
    ],
    [for id in range(1, var.rabbitmq.nodes + 1) : "cluster_formation.classic_config.nodes.${id} = rabbit@rabbitmq-${id}"],
    [
      # Quorum queues keep a copy on every node. A queue declared as classic does not.
      "default_queue_type = quorum",
      "END",
      "exec docker-entrypoint.sh rabbitmq-server",
    ]
  ))

  published_ports = merge(
    { for broker, settings in local.brokers : broker => settings.port },
    { for key, port in local.kafka_broker_ports : local.nodes[key].host => port },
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

# AWS writes access logs of a network balancer only for TLS listeners, and these are TCP.
resource "aws_lb" "this" { # NOSONAR
  name_prefix                      = "mp-nlb"
  internal                         = true
  load_balancer_type               = "network"
  security_groups                  = [aws_security_group.nlb.id]
  subnets                          = var.subnet_ids
  enable_cross_zone_load_balancing = true
}

resource "aws_lb_target_group" "node" {
  for_each             = local.brokers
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
  for_each          = local.brokers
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
  target_group_arn = aws_lb_target_group.node[each.value.broker].arn
  target_id        = aws_instance.node[each.key].id
  port             = each.value.port
}

# The address of each Kafka broker of a cluster.
resource "aws_lb_target_group" "kafka_broker" {
  for_each             = local.kafka_broker_ports
  name_prefix          = "mp-kfk"
  port                 = local.nodes[each.key].port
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

resource "aws_lb_listener" "kafka_broker" {
  for_each          = local.kafka_broker_ports
  load_balancer_arn = aws_lb.this.arn
  port              = each.value
  protocol          = "TCP"
  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.kafka_broker[each.key].arn
  }
}

resource "aws_lb_target_group_attachment" "kafka_broker" {
  for_each         = local.kafka_broker_ports
  target_group_arn = aws_lb_target_group.kafka_broker[each.key].arn
  target_id        = aws_instance.node[each.key].id
  port             = local.nodes[each.key].port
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

# The nodes of a cluster also talk to each other.
resource "aws_security_group" "cluster" {
  for_each    = local.clusters
  name_prefix = "${var.name}-${each.key}-cluster-"
  description = "Traffic between the ${each.key} nodes."
  vpc_id      = var.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "cluster" {
  for_each                     = local.cluster_rules
  security_group_id            = aws_security_group.cluster[each.value.broker].id
  referenced_security_group_id = aws_security_group.cluster[each.value.broker].id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}

resource "aws_vpc_security_group_egress_rule" "cluster" {
  for_each                     = local.cluster_rules
  security_group_id            = aws_security_group.cluster[each.value.broker].id
  referenced_security_group_id = aws_security_group.cluster[each.value.broker].id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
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
  vpc_security_group_ids      = concat([aws_security_group.node[each.key].id], each.value.count > 1 ? [aws_security_group.cluster[each.value.broker].id] : [])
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
    name         = each.value.broker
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
        awslogs-stream-prefix = each.value.broker
      }
    }
    },
    { for key in ["user"] : key => each.value.user if each.value.user != null },
    { for key in ["secrets"] : key => [for name, reference in local.secrets[each.value.broker] : { name = name, valueFrom = reference }] if length(local.secrets[each.value.broker]) > 0 },
    { for key in ["extraHosts"] : key => local.peers[each.value.broker] if each.value.count > 1 },
    { for key in ["entryPoint"] : key => ["sh", "-c"] if each.value.broker == "rabbitmq" && each.value.count > 1 },
    { for key in ["command"] : key => [local.rabbitmq_cluster_start] if each.value.broker == "rabbitmq" && each.value.count > 1 }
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
