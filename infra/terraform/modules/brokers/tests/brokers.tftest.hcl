mock_provider "aws" {
  mock_data "aws_ssm_parameter" {
    defaults = { value = "ami-0123456789abcdef0" }
  }
  mock_data "aws_subnet" {
    defaults = { availability_zone = "us-east-1a" }
  }
  mock_resource "aws_lb" {
    defaults = {
      arn      = "arn:aws:elasticloadbalancing:us-east-1:123456789012:loadbalancer/net/mp-nlb/0123456789abcdef"
      dns_name = "brokers.internal.example"
    }
  }
  mock_resource "aws_lb_target_group" {
    defaults = { arn = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/mp-brk/0123456789abcdef" }
  }
  mock_resource "aws_ecs_task_definition" {
    defaults = { arn = "arn:aws:ecs:us-east-1:123456789012:task-definition/brokers:1" }
  }
}

variables {
  name                      = "mp-stg-use1-brokers"
  region                    = "us-east-1"
  vpc_id                    = "vpc-0123456789abcdef0"
  subnet_ids                = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
  cluster_arn               = "arn:aws:ecs:us-east-1:123456789012:cluster/mp-stg-use1-ecs"
  execution_role_arn        = "arn:aws:iam::123456789012:role/LabRole"
  client_security_group_ids = { identity = "sg-0123456789abcdef0" }
}

run "private_brokers_with_their_own_disk" {
  command = apply
  assert {
    condition     = length(aws_instance.node) == 2 && alltrue([for node in aws_instance.node : !node.associate_public_ip_address && node.metadata_options[0].http_tokens == "required"])
    error_message = "Each broker needs a private instance that requires IMDSv2."
  }
  assert {
    condition     = length(aws_ebs_volume.data) == 2 && alltrue([for volume in aws_ebs_volume.data : volume.encrypted])
    error_message = "Each broker needs its own encrypted data volume."
  }
  assert {
    condition     = aws_lb.this.internal && aws_lb.this.load_balancer_type == "network" && toset([for listener in aws_lb_listener.node : listener.port]) == toset([9092, 5672])
    error_message = "Only the AMQP and Kafka client ports are published, on an internal NLB."
  }
  assert {
    condition     = alltrue([for service in aws_ecs_service.node : service.launch_type == "EC2" && service.deployment_minimum_healthy_percent == 0 && service.deployment_maximum_percent == 100])
    error_message = "A broker task must stop before its replacement starts."
  }
  assert {
    condition     = strcontains(aws_instance.node["kafka"].user_data, "\"mentora.node\":\"mp-stg-use1-brokers-kafka\"") && one(aws_ecs_service.node["kafka"].placement_constraints).expression == "attribute:mentora.node == mp-stg-use1-brokers-kafka"
    error_message = "Each broker task must run on its own instance."
  }
  assert {
    condition     = contains(jsondecode(aws_ecs_task_definition.node["kafka"].container_definitions)[0].environment, { name = "KAFKA_ADVERTISED_LISTENERS", value = "CLIENT://brokers.internal.example:9092,INTERNAL://localhost:29092" })
    error_message = "Clients must reach Kafka through the load balancer, and the broker itself through localhost."
  }
  assert {
    condition     = jsondecode(aws_ecs_task_definition.node["rabbitmq"].container_definitions)[0].user == "100:101"
    error_message = "RabbitMQ and its health check must not run as root."
  }
  assert {
    condition     = !can(jsondecode(aws_ecs_task_definition.node["rabbitmq"].container_definitions)[0].secrets)
    error_message = "Without secrets, the RabbitMQ task must not declare any."
  }
}

run "only_allowed_services_connect" {
  command = apply
  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.clients_to_nlb) == 2 && length(aws_vpc_security_group_egress_rule.clients_to_nlb) == 2
    error_message = "Each client needs a rule per published port, in both directions."
  }
  assert {
    condition     = alltrue([for rule in aws_vpc_security_group_ingress_rule.clients_to_nlb : rule.cidr_ipv4 == null]) && alltrue([for rule in aws_vpc_security_group_ingress_rule.nlb_to_node : rule.cidr_ipv4 == null])
    error_message = "Inbound traffic is only allowed from security groups."
  }
  assert {
    condition     = length(aws_ecs_service.eureka) == 0 && output.eureka_url == null
    error_message = "Eureka is not created without an image."
  }
}

run "eureka_on_fargate_behind_the_same_balancer" {
  command = apply
  variables {
    eureka = { image = "123456789012.dkr.ecr.us-east-1.amazonaws.com/eureka-server:v1" }
  }
  assert {
    condition     = aws_ecs_service.eureka["eureka"].launch_type == "FARGATE" && !aws_ecs_service.eureka["eureka"].network_configuration[0].assign_public_ip
    error_message = "Eureka must run on Fargate without a public address."
  }
  assert {
    condition     = aws_lb_listener.eureka["eureka"].port == 8761 && length(aws_vpc_security_group_ingress_rule.clients_to_nlb) == 3
    error_message = "Eureka must be published on the internal NLB for the allowed services."
  }
}

run "rabbitmq_user_by_reference" {
  command = apply
  variables {
    rabbitmq = {
      user_secret_arn     = "arn:aws:secretsmanager:us-east-1:123456789012:secret:mp/rabbitmq/user-abc123"
      password_secret_arn = "arn:aws:secretsmanager:us-east-1:123456789012:secret:mp/rabbitmq/password-abc123"
    }
  }
  assert {
    condition     = length(jsondecode(aws_ecs_task_definition.node["rabbitmq"].container_definitions)[0].secrets) == 2
    error_message = "RabbitMQ must receive its user by reference."
  }
}

run "three_nodes_per_broker_in_three_zones" {
  command = apply
  variables {
    subnet_ids = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1", "subnet-0123456789abcdef2"]
    kafka      = { nodes = 3 }
    rabbitmq = {
      nodes               = 3
      user_secret_arn     = "arn:aws:secretsmanager:us-east-1:123456789012:secret:mp/rabbitmq/user-abc123"
      password_secret_arn = "arn:aws:secretsmanager:us-east-1:123456789012:secret:mp/rabbitmq/password-abc123"
      cookie_secret_arn   = "arn:aws:secretsmanager:us-east-1:123456789012:secret:mp/rabbitmq/cookie-abc123"
    }
  }
  assert {
    condition     = length(aws_instance.node) == 6 && length(aws_ebs_volume.data) == 6 && length(aws_ecs_service.node) == 6
    error_message = "Each of the six nodes needs its instance, volume and service."
  }
  assert {
    condition     = length(distinct([for key in ["kafka", "kafka-2", "kafka-3"] : aws_instance.node[key].subnet_id])) == 3 && length(distinct([for key in ["rabbitmq", "rabbitmq-2", "rabbitmq-3"] : aws_instance.node[key].subnet_id])) == 3
    error_message = "The nodes of a broker must be in different zones."
  }
  assert {
    condition     = toset([for listener in aws_lb_listener.node : listener.port]) == toset([9092, 5672]) && toset([for listener in aws_lb_listener.kafka_broker : listener.port]) == toset([9101, 9102, 9103])
    error_message = "Each Kafka broker needs a port of its own besides the shared addresses."
  }
  assert {
    condition     = contains(jsondecode(aws_ecs_task_definition.node["kafka-2"].container_definitions)[0].environment, { name = "KAFKA_ADVERTISED_LISTENERS", value = "CLIENT://brokers.internal.example:9102,INTERNAL://kafka-2:29092" })
    error_message = "A broker must be advertised with its own port for clients and its own name for the others."
  }
  assert {
    condition = alltrue([for name, value in {
      KAFKA_DEFAULT_REPLICATION_FACTOR       = "3"
      KAFKA_MIN_INSYNC_REPLICAS              = "2"
      KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR = "3"
      KAFKA_CONTROLLER_QUORUM_VOTERS         = "1@kafka-1:9093,2@kafka-2:9093,3@kafka-3:9093"
    } : contains(jsondecode(aws_ecs_task_definition.node["kafka"].container_definitions)[0].environment, { name = name, value = value })])
    error_message = "Messages must be replicated on the three brokers and confirmed by two."
  }
  assert {
    condition     = [for peer in jsondecode(aws_ecs_task_definition.node["rabbitmq"].container_definitions)[0].extraHosts : peer.hostname] == ["rabbitmq-1", "rabbitmq-2", "rabbitmq-3"]
    error_message = "Each node must find the others by name."
  }
  assert {
    condition     = strcontains(jsondecode(aws_ecs_task_definition.node["rabbitmq-3"].container_definitions)[0].command[0], "cluster_formation.classic_config.nodes.3 = rabbit@rabbitmq-3") && length(jsondecode(aws_ecs_task_definition.node["rabbitmq-3"].container_definitions)[0].secrets) == 3
    error_message = "The nodes must form one cluster with a shared cookie, received by reference."
  }
  assert {
    condition     = toset([for rule in aws_vpc_security_group_ingress_rule.cluster : rule.from_port]) == toset([9093, 29092, 4369, 25672]) && alltrue([for rule in aws_vpc_security_group_ingress_rule.cluster : rule.cidr_ipv4 == null && rule.referenced_security_group_id == rule.security_group_id])
    error_message = "Replication traffic is only allowed between the nodes of one broker."
  }
}

run "reject_two_nodes" {
  command = plan
  variables {
    kafka = { nodes = 2 }
  }
  expect_failures = [var.kafka]
}

run "reject_cluster_without_cookie" {
  command = plan
  variables {
    subnet_ids = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1", "subnet-0123456789abcdef2"]
    rabbitmq   = { nodes = 3 }
  }
  expect_failures = [var.rabbitmq]
}

run "reject_password_value" {
  command = plan
  variables {
    rabbitmq = { user_secret_arn = "mentora", password_secret_arn = "not-a-secret" }
  }
  expect_failures = [var.rabbitmq]
}

run "reject_unversioned_image" {
  command = plan
  variables {
    kafka = { image = "apache/kafka:latest" }
  }
  expect_failures = [var.kafka]
}
