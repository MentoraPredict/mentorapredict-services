mock_provider "aws" {}

variables {
  name               = "mp-staging-ecs"
  region             = "us-east-1"
  vpc_id             = "vpc-0123456789abcdef0"
  subnet_ids         = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
  execution_role_arn = "arn:aws:iam::123456789012:role/ecs-execution"
  services = {
    identity = { image = "123456789012.dkr.ecr.us-east-1.amazonaws.com/identity:v1", port = 8080 }
    tenant   = { image = "123456789012.dkr.ecr.us-east-1.amazonaws.com/tenant:v1", port = 9090, protocol = "grpc" }
  }
}

run "private_services" {
  command = plan
  assert {
    condition     = aws_ecs_service.service["identity"].network_configuration[0].assign_public_ip == false && aws_ecs_service.service["identity"].launch_type == "FARGATE"
    error_message = "Fargate services must use private addresses."
  }
  assert {
    condition     = jsondecode(aws_ecs_task_definition.service["tenant"].container_definitions)[0].portMappings[0].appProtocol == "grpc"
    error_message = "The service must preserve its configured gRPC application protocol."
  }
}

run "reject_latest" {
  command = plan
  variables {
    services = { identity = { image = "identity:latest", port = 8080 } }
  }
  expect_failures = [var.services]
}

