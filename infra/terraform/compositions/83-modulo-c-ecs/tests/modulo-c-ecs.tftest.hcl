mock_provider "aws" {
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
    EUREKA_ENABLED  = "true"
    EUREKA_URL      = "http://brokers.internal:8761/eureka/"
  }
  database_max_connections               = 10
  kafka_bootstrap_brokers                = "kafka.internal:9092"
  kafka_cluster_arn                      = ""
  kafka_security_group_id                = "sg-0123456789abcdef2"
  kafka_port                             = 9092
  alb_listener_arn                       = null
  target_group_arns                      = {}
  eureka_security_group_id               = "sg-0123456789abcdef5"
  eureka_port                            = 8761
  service_dependencies                   = { "classroom-service" = ["attendance-service"] }
  log_retention_days                     = 30
  ssm_prefix                             = "/mentora/staging/modulo-c"
  authorization_valkey_secret_arn        = "arn:aws:secretsmanager:us-east-1:123456789012:secret:valkey-abc123"
  authorization_valkey_security_group_id = "sg-0123456789abcdef6"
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
    id                = "subnet-0123456789abcdef1"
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

run "wires_eureka_metadata_and_direct_dependency_ports" {
  command = apply

  assert {
    condition = (
      local.ecs_services["classroom-service"].environment["EUREKA_ENABLED"] == "true" &&
      local.ecs_services["classroom-service"].environment["EUREKA_URL"] == "http://brokers.internal:8761/eureka/" &&
      local.ecs_services["classroom-service"].environment["ATT_GRPC_PORT"] == "9095" &&
      !contains(keys(local.ecs_services["classroom-service"].environment), "ATT_GRPC_HOST")
    )
    error_message = "classroom-service must reach attendance-service through Eureka, without a static alias."
  }
  assert {
    condition = (
      length(local.ecs_services["attendance-service"].extra_ports) == 1 &&
      local.ecs_services["attendance-service"].extra_ports[0].name == "grpc" &&
      local.ecs_services["attendance-service"].extra_ports[0].port == 9095
    )
    error_message = "attendance-service must publish its gRPC extra port so the dependency firewall opens it."
  }
  assert {
    condition = (
      length(module.ecs.service_arns) == 2 &&
      length(module.ecs.task_security_group_ids) == 2 &&
      length(var.service_dependencies["classroom-service"]) == 1 &&
      var.service_dependencies["classroom-service"][0] == "attendance-service"
    )
    error_message = "The composition must deploy both services and pass the declared dependency to the module."
  }
}
