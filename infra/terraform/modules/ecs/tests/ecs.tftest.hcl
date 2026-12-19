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
  variables {
    service_name_prefix = "mp-stg-use1-"
  }
  assert {
    condition     = aws_ecs_service.service["identity"].name == "mp-stg-use1-identity" && jsondecode(aws_ecs_task_definition.service["identity"].container_definitions)[0].name == "identity"
    error_message = "The ECS service takes the prefix and the container keeps the bare name."
  }
  assert {
    condition     = aws_ecs_service.service["identity"].network_configuration[0].assign_public_ip == false && aws_ecs_service.service["identity"].launch_type == "FARGATE"
    error_message = "Fargate services must use private addresses."
  }
  assert {
    condition     = one(aws_ecs_service.service["identity"].deployment_circuit_breaker).enable && one(aws_ecs_service.service["identity"].deployment_circuit_breaker).rollback
    error_message = "ECS must detect failed rolling deployments and request rollback."
  }
  assert {
    condition     = jsondecode(aws_ecs_task_definition.service["tenant"].container_definitions)[0].portMappings[0].appProtocol == "grpc"
    error_message = "The service must preserve its configured gRPC application protocol."
  }
  assert {
    condition     = length(aws_security_group.tasks) == 2 && length(aws_vpc_security_group_ingress_rule.service) == 0
    error_message = "Each service must have a separate security group without implicit inter-service ingress."
  }
}

run "secrets_by_reference" {
  command = plan
  variables {
    services = {
      identity = {
        image   = "123456789012.dkr.ecr.us-east-1.amazonaws.com/identity:v1"
        port    = 8080
        secrets = { DB_PASSWORD = "arn:aws:secretsmanager:us-east-1:123456789012:secret:mp/identity/db-abc123" }
      }
      tenant = { image = "123456789012.dkr.ecr.us-east-1.amazonaws.com/tenant:v1", port = 9090 }
    }
  }
  assert {
    condition     = jsondecode(aws_ecs_task_definition.service["identity"].container_definitions)[0].secrets[0].name == "DB_PASSWORD"
    error_message = "The container must receive its secrets by reference."
  }
  assert {
    condition     = !can(jsondecode(aws_ecs_task_definition.service["tenant"].container_definitions)[0].secrets)
    error_message = "A service without secrets must keep its task definition unchanged."
  }
}

run "reject_secret_value" {
  command = plan
  variables {
    services = { identity = { image = "identity:v1", port = 8080, secrets = { DB_PASSWORD = "not-an-arn" } } }
  }
  expect_failures = [var.services]
}

run "reject_latest" {
  command = plan
  variables {
    services = { identity = { image = "identity:latest", port = 8080 } }
  }
  expect_failures = [var.services]
}

run "cluster_without_services" {
  command = plan
  variables {
    services = {}
  }
  assert {
    condition     = aws_ecs_cluster.this.name == "mp-staging-ecs" && length(aws_ecs_service.service) == 0 && length(aws_security_group.tasks) == 0
    error_message = "An empty service map must retain the cluster without creating tasks or their security groups."
  }
}

run "attach_target_group" {
  command = plan
  variables {
    target_group_arns = { identity = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/identity/1234567890123456" }
  }
  assert {
    condition     = one(aws_ecs_service.service["identity"].load_balancer).container_name == "identity" && one(aws_ecs_service.service["identity"].load_balancer).container_port == 8080
    error_message = "The target group must register the correct ECS container and port."
  }
}

run "explicit_service_connections" {
  command = plan
  variables {
    service_connections = { identity_to_tenant = { source = "identity", destination = "tenant", port = 9090 } }
  }
  assert {
    condition     = length(aws_security_group.tasks) == 2 && length(aws_vpc_security_group_ingress_rule.service) == 1 && aws_vpc_security_group_ingress_rule.service["identity_to_tenant"].from_port == 9090
    error_message = "Each service needs its own group and only declared connections should create ingress rules."
  }
}


run "tasks_of_a_service_form_a_cluster" {
  command = plan
  variables {
    services = {
      keycloak = { image = "123456789012.dkr.ecr.us-east-1.amazonaws.com/keycloak:v1", port = 8080, cluster_ports = [7800, 57800] }
    }
  }
  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.cluster) == 2 && length(aws_vpc_security_group_egress_rule.cluster) == 2
    error_message = "The tasks must reach each other on their cluster ports."
  }
}
