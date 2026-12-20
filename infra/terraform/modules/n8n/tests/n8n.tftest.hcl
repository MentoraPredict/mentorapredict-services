mock_provider "aws" {}

variables {
  name                      = "mp-staging-n8n"
  region                    = "us-east-1"
  vpc_id                    = "vpc-0123456789abcdef0"
  cluster_arn               = "arn:aws:ecs:us-east-1:123456789012:cluster/mp-staging-ecs"
  application_subnet_ids    = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
  data_subnet_ids           = ["subnet-0123456789abcdef2", "subnet-0123456789abcdef3"]
  execution_role_arn        = "arn:aws:iam::123456789012:role/ecs-execution"
  image                     = "n8nio/n8n:2.49.8@sha256:9a83f64039070a846723cdf7d95b85db9ad1e6fadb38cad1ca12eceb04e04f33"
  db_ca_certificate         = "-----BEGIN CERTIFICATE-----\nexample\n-----END CERTIFICATE-----"
  bastion_security_group_id = "sg-0123456789abcdef1"
  secret_arns = {
    encryption_key = "arn:aws:secretsmanager:us-east-1:123456789012:secret:n8n/encryption-key-AbCdEf"
    db_password    = "arn:aws:secretsmanager:us-east-1:123456789012:secret:n8n/db-password-AbCdEf"
  }
}

run "private_single_instance" {
  command = plan

  assert {
    condition     = aws_ecs_service.this.launch_type == "FARGATE" && aws_ecs_service.this.network_configuration[0].assign_public_ip == false
    error_message = "n8n must run on Fargate without a public address."
  }
  assert {
    condition     = aws_ecs_service.this.desired_count == 1 && aws_ecs_service.this.deployment_maximum_percent == 100 && aws_ecs_service.this.deployment_minimum_healthy_percent == 0
    error_message = "A deployment must never run two instances."
  }
  assert {
    condition     = aws_db_instance.this.publicly_accessible == false && aws_db_instance.this.storage_encrypted
    error_message = "The database must be private and encrypted."
  }
  assert {
    condition     = aws_vpc_security_group_ingress_rule.editor_from_bastion.referenced_security_group_id == var.bastion_security_group_id && aws_vpc_security_group_ingress_rule.editor_from_bastion.cidr_ipv4 == null
    error_message = "Only the bastion may reach the editor."
  }
}

run "stopped" {
  command = plan
  variables {
    desired_count = 0
  }
  assert {
    condition     = aws_ecs_service.this.desired_count == 0
    error_message = "n8n must be able to stay stopped."
  }
}

run "rejects_two_instances" {
  command = plan
  variables {
    desired_count = 2
  }
  expect_failures = [var.desired_count]
}

run "rejects_unpinned_image" {
  command = plan
  variables {
    image = "n8nio/n8n:2.49.8"
  }
  expect_failures = [var.image]
}

run "no_broker_access_without_brokers" {
  command = plan
  assert {
    condition     = length(aws_vpc_security_group_egress_rule.rabbitmq) == 0 && length(aws_vpc_security_group_ingress_rule.rabbitmq) == 0
    error_message = "Without brokers there is nothing to open."
  }
}

run "reaches_only_rabbitmq" {
  command = plan
  variables {
    broker_security_group_id = "sg-0123456789abcdef2"
  }
  assert {
    condition     = aws_vpc_security_group_egress_rule.rabbitmq[0].from_port == 5672 && aws_vpc_security_group_egress_rule.rabbitmq[0].to_port == 5672 && aws_vpc_security_group_egress_rule.rabbitmq[0].referenced_security_group_id == var.broker_security_group_id
    error_message = "n8n may only reach RabbitMQ on the load balancer of the brokers."
  }
  assert {
    condition     = aws_vpc_security_group_ingress_rule.rabbitmq[0].security_group_id == var.broker_security_group_id && aws_vpc_security_group_ingress_rule.rabbitmq[0].cidr_ipv4 == null
    error_message = "The brokers must accept n8n by its security group, not by address."
  }
}
