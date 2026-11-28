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
