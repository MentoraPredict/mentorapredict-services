mock_provider "aws" {
  mock_resource "aws_lb" {
    defaults = {
      arn      = "arn:aws:elasticloadbalancing:us-east-1:123456789012:loadbalancer/net/mp-cnl/0123456789abcdef"
      dns_name = "internal-mp-cnl-123456.us-east-1.elb.amazonaws.com"
    }
  }
  mock_resource "aws_lb_target_group" {
    defaults = {
      arn = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/mp-cxt/0123456789abcdef"
    }
  }
  mock_resource "aws_ecs_task_definition" {
    defaults = {
      arn = "arn:aws:ecs:us-east-1:123456789012:task-definition/modulo-c:1"
    }
  }
  mock_resource "aws_security_group" {
    defaults = {
      id = "sg-0123456789abcdef0"
    }
  }
}

variables {
  region                 = "us-east-1"
  environment            = "staging"
  owner                  = "module-c"
  cost_center            = "engineering"
  infrastructure_version = "test"
  cluster_name           = "shared-qa-cluster"
  execution_role_arn     = "arn:aws:iam::123456789012:role/LabRole"
  vpc_id                 = "vpc-0123456789abcdef0"
  vpc_cidr_block         = "10.20.0.0/16"
  private_subnet_ids     = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
  data_state_bucket      = "state-bucket"
  data_state_key         = "80-modulo-c/terraform.tfstate"
  data_state_region      = "us-east-1"
  enabled_services       = ["AUL", "ATT"]
  image_uris = {
    AUL = "123456789012.dkr.ecr.us-east-1.amazonaws.com/classroom-service:v1"
    ATT = "123456789012.dkr.ecr.us-east-1.amazonaws.com/attendance-service:v1"
  }
  service_profiles = {
    AUL = {
      port       = 8080, cpu = 512, memory = 1024, desired_count = 1, min_count = 1, max_count = 2,
      target_cpu = 60, target_memory = 70, db_pool_max = 5
      environment = {
        ATT_GRPC_HOST = "attendance-service-grpc"
        ATT_GRPC_PORT = "9095"
      }
    }
    ATT = {
      port        = 8080, cpu = 512, memory = 1024, desired_count = 1, min_count = 1, max_count = 2,
      target_cpu  = 60, target_memory = 70, db_pool_max = 5
      extra_ports = [{ name = "grpc", port = 9095, app_protocol = "grpc" }]
    }
  }
  common_environment = {
    JWT_ISSUER_URI  = "https://identity.qa.mentorapredict.internal"
    JWT_JWK_SET_URI = "http://alb.internal/oauth2/jwks"
    EUREKA_ENABLED  = "false"
  }
  database_max_connections = 10
  kafka_bootstrap_brokers  = "kafka.internal:9092"
  kafka_cluster_arn        = ""
  kafka_security_group_id  = "sg-0123456789abcdef2"
  kafka_port               = 9092
  alb_listener_arn         = null
  target_group_arns        = {}
  service_dependencies     = { "classroom-service" = ["attendance-service"] }
  service_connect_enabled  = false
  log_retention_days       = 30
  ssm_prefix               = "/mentora/staging/modulo-c"
}

override_data {
  target = data.aws_ecs_cluster.shared
  values = {
    cluster_name = "shared-qa-cluster"
    arn          = "arn:aws:ecs:us-east-1:123456789012:cluster/shared-qa-cluster"
  }
}

override_data {
  target = data.aws_vpc.shared
  values = {
    id         = "vpc-0123456789abcdef0"
    cidr_block = "10.20.0.0/16"
  }
}

override_data {
  target = data.aws_subnet.private["subnet-0123456789abcdef0"]
  values = {
    id                = "subnet-0123456789abcdef0"
    vpc_id            = "vpc-0123456789abcdef0"
    availability_zone = "us-east-1a"
  }
}

override_data {
  target = data.aws_subnet.private["subnet-0123456789abcdef1"]
  values = {
    vpc_id            = "vpc-0123456789abcdef0"
    availability_zone = "us-east-1b"
  }
}

override_data {
  target = data.terraform_remote_state.modulo_c_data
  values = {
    outputs = {
      rds_address               = "rds.internal"
      rds_port                  = 5432
      rds_security_group_id     = "sg-0123456789abcdef3"
      valkey_endpoint           = "valkey.internal"
      valkey_port               = 6379
      valkey_secret_arn         = "arn:aws:secretsmanager:us-east-1:123456789012:secret:valkey"
      valkey_security_group_id  = "sg-0123456789abcdef4"
      service_secret_arns       = { AUL = "arn:aws:secretsmanager:us-east-1:123456789012:secret:aul-runtime", ATT = "arn:aws:secretsmanager:us-east-1:123456789012:secret:att-runtime" }
      service_owner_secret_arns = { AUL = "arn:aws:secretsmanager:us-east-1:123456789012:secret:aul-owner", ATT = "arn:aws:secretsmanager:us-east-1:123456789012:secret:att-owner" }
      service_role_arns         = { AUL = "arn:aws:iam::123456789012:role/LabRole", ATT = "arn:aws:iam::123456789012:role/LabRole" }
    }
  }
}

run "qa_internal_nlb_carries_the_attendance_grpc_extra_port" {
  command = apply

  assert {
    condition = (
      length(aws_lb.modulo_c) == 1 &&
      aws_lb.modulo_c[0].internal &&
      aws_lb.modulo_c[0].load_balancer_type == "network" &&
      length(aws_lb_listener.extra) == 1 &&
      aws_lb_listener.extra["attendance-service-grpc"].port == 9095
    )
    error_message = "QA must create an internal TCP listener for the attendance gRPC port."
  }
  assert {
    condition = (
      length(aws_lb_target_group.extra) == 1 &&
      aws_lb_target_group.extra["attendance-service-grpc"].port == 9095 &&
      aws_lb_target_group.extra["attendance-service-grpc"].target_type == "ip" &&
      aws_lb_target_group.extra["attendance-service-grpc"].protocol == "TCP"
    )
    error_message = "The NLB target group must reach attendance-service by IP on port 9095."
  }
  assert {
    condition = (
      length(aws_vpc_security_group_ingress_rule.nlb_from_source) == 1 &&
      length(aws_vpc_security_group_egress_rule.source_to_nlb) == 1 &&
      length(aws_vpc_security_group_ingress_rule.nlb_to_destination) == 1 &&
      length(aws_vpc_security_group_egress_rule.nlb_to_destination) == 1 &&
      aws_vpc_security_group_egress_rule.source_to_nlb["classroom-service-attendance-service-grpc"].to_port == 9095
    )
    error_message = "Both legs of the NLB path must allow TCP 9095 between the task groups and the NLB."
  }
  assert {
    condition = (
      local.ecs_services["classroom-service"].environment.ATT_GRPC_HOST == aws_lb.modulo_c[0].dns_name &&
      local.ecs_services["classroom-service"].environment.ATT_GRPC_PORT == "9095"
    )
    error_message = "classroom-service must call attendance-service through the NLB DNS name on port 9095."
  }
  assert {
    condition     = module.ecs.service_connect_namespace_arn == null && length(module.ecs.service_arns) == 2
    error_message = "Service Connect must stay off while the NLB carries the dependency."
  }
}

run "service_connect_enabled_keeps_the_namespace_and_skips_the_nlb" {
  command = apply
  variables {
    service_connect_enabled = true
  }

  assert {
    condition = (
      length(aws_lb.modulo_c) == 0 &&
      length(aws_lb_target_group.extra) == 0 &&
      length(aws_lb_listener.extra) == 0 &&
      length(aws_vpc_security_group_ingress_rule.nlb_from_source) == 0 &&
      length(aws_vpc_security_group_egress_rule.source_to_nlb) == 0
    )
    error_message = "Service Connect mode must not create the internal NLB or its rules."
  }
  assert {
    condition = (
      local.ecs_services["classroom-service"].environment.ATT_GRPC_HOST == "attendance-service-grpc" &&
      module.ecs.service_connect_namespace_arn != null
    )
    error_message = "Service Connect mode must keep the namespace alias as the classroom gRPC host."
  }
}
