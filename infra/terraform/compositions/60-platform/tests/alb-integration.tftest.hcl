mock_provider "aws" {}

variables {
  region                 = "us-east-1"
  owner                  = "plataforma"
  cost_center            = "test"
  confidentiality        = "interno"
  infrastructure_version = "test"
  vpc_id                 = "vpc-0123456789abcdef0"
  subnet_ids             = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
  execution_role_arn     = "arn:aws:iam::123456789012:role/ecs-execution"
  services = {
    sample = { image = "123456789012.dkr.ecr.us-east-1.amazonaws.com/sample:v1", port = 80 }
  }
}

run "ecs_without_alb" {
  command = plan
  assert {
    condition     = length(module.alb) == 0 && length(aws_vpc_security_group_ingress_rule.alb_to_tasks) == 0
    error_message = "The default must leave ECS services without an ALB."
  }
}

run "ecs_with_alb" {
  command = plan
  variables {
    alb = {
      routes = { sample = { path_patterns = ["/*"], priority = 10 } }
    }
  }
  assert {
    condition     = module.ecs.services["sample"].container_port == 80 && length(aws_vpc_security_group_ingress_rule.alb_to_tasks) == 1
    error_message = "The internal ALB must register the ECS container on its configured port."
  }
}

run "reject_unknown_service" {
  command = plan
  variables {
    alb = {
      routes = {
        sample  = { path_patterns = ["/sample/*"], priority = 10 }
        missing = { path_patterns = ["/missing/*"], priority = 20 }
      }
    }
  }
  expect_failures = [var.alb]
}

run "data_connection_opens_both_sides" {
  command = plan
  variables {
    data_connections = {
      database = { service = "sample", security_group_id = "sg-0123456789abcdef0", port = 5432 }
    }
  }
  assert {
    condition     = aws_vpc_security_group_egress_rule.data["database"].to_port == 5432 && aws_vpc_security_group_ingress_rule.data["database"].security_group_id == "sg-0123456789abcdef0"
    error_message = "A service must be able to leave towards its data store, and the store must accept it."
  }
}

run "reject_data_connection_of_unknown_service" {
  command = plan
  variables {
    data_connections = {
      database = { service = "missing", security_group_id = "sg-0123456789abcdef0", port = 5432 }
    }
  }
  expect_failures = [var.data_connections]
}

run "callers_and_the_bastion_reach_the_alb" {
  command = plan
  variables {
    alb                       = { routes = { sample = { path_patterns = ["/*"], priority = 10 } } }
    alb_callers               = ["sample"]
    bastion_security_group_id = "sg-0123456789abcdef0"
  }
  assert {
    condition     = toset(keys(aws_vpc_security_group_ingress_rule.from_clients)) == toset(["sample", "bastion"]) && aws_vpc_security_group_egress_rule.to_alb["bastion"].to_port == 80
    error_message = "A caller and the bastion must reach the listener of the internal ALB."
  }
}

run "reject_an_unknown_caller" {
  command = plan
  variables {
    alb         = { routes = { sample = { path_patterns = ["/*"], priority = 10 } } }
    alb_callers = ["missing"]
  }
  expect_failures = [var.alb_callers]
}

run "no_telemetry_by_default" {
  command = plan
  assert {
    condition     = length(local.services["sample"].environment) == 0
    error_message = "Without otel the services must not change."
  }
}

run "telemetry_of_the_listed_services" {
  command = plan
  variables {
    otel = {
      collector_endpoint = "http://observability.mp-staging-obs.internal:4318"
      environment        = "qa"
      services           = { sample = "a" }
    }
  }
  assert {
    condition     = local.services["sample"].environment.OTEL_SERVICE_NAME == "sample" && strcontains(local.services["sample"].environment.OTEL_RESOURCE_ATTRIBUTES, "modulo=a")
    error_message = "A listed service must send its name and module."
  }
}

run "reject_telemetry_of_an_unknown_service" {
  command = plan
  variables {
    otel = {
      collector_endpoint = "http://observability.mp-staging-obs.internal:4318"
      environment        = "qa"
      services           = { missing = "a" }
    }
  }
  expect_failures = [var.otel]
}
