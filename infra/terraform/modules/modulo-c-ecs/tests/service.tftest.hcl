mock_provider "aws" {
  mock_resource "aws_security_group" {
    defaults = {
      id = "sg-task"
    }
  }
}

run "plans_one_private_fargate_service" {
  command = plan
  variables {
    name_prefix                     = "test-staging-use1"
    environment                     = "staging"
    region                          = "us-east-1"
    cluster_name                    = "shared-qa-cluster"
    cluster_arn                     = "arn:aws:ecs:us-east-1:123456789012:cluster/shared-qa-cluster"
    execution_role_arn              = "arn:aws:iam::123456789012:role/shared-execution"
    vpc_id                          = "vpc-0123456789abcdef0"
    vpc_cidr_block                  = "10.20.0.0/16"
    private_subnet_ids              = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
    database_security_group_id      = "sg-0123456789abcdef0"
    cache_security_group_id         = "sg-0123456789abcdef1"
    kafka_security_group_id         = null
    kafka_port                      = 9092
    s3_prefix_list_id               = null
    vpc_endpoint_security_group_ids = []
    alb_security_group_id           = null
    target_group_arns               = {}
    service_dependencies            = {}
    log_retention_days              = 30
    log_kms_key_arn                 = null
    alarm_topic_arn                 = null
    ssm_prefix                      = "/mentora/staging/modulo-c"
    tags                            = { Environment = "staging" }
    task_role_arns = {
      "classroom-service" = "arn:aws:iam::123456789012:role/mentora-qa-aul"
    }
    services = {
      "classroom-service" = {
        service_code                      = "AUL"
        level                             = 1
        image                             = "123456789012.dkr.ecr.us-east-1.amazonaws.com/classroom-service:v1.0.0"
        port                              = 8080
        cpu                               = 512
        memory                            = 1024
        desired_count                     = 1
        min_count                         = 1
        max_count                         = 2
        target_cpu                        = 60
        target_memory                     = 70
        valkey_enabled                    = false
        kafka_enabled                     = false
        s3_enabled                        = false
        environment                       = {}
        secrets                           = {}
        health_check_grace_period_seconds = 60
      }
    }
  }
  assert {
    condition     = length(output.service_arns) == 1
    error_message = "The module must plan one ECS service for the enabled catalogue entry."
  }
  assert {
    condition     = output.task_role_arns["classroom-service"] == "arn:aws:iam::123456789012:role/mentora-qa-aul"
    error_message = "The module must reuse the task role ARN supplied by 80-modulo-c instead of creating one."
  }
  assert {
    condition     = length(aws_vpc_security_group_egress_rule.alb_to_tasks) == 0
    error_message = "Without a target group the module must not open egress from an ALB security group."
  }
}

run "allows_the_shared_alb_to_reach_the_target_group_task" {
  command = apply
  variables {
    name_prefix                     = "test-staging-use1"
    environment                     = "staging"
    region                          = "us-east-1"
    cluster_name                    = "shared-qa-cluster"
    cluster_arn                     = "arn:aws:ecs:us-east-1:123456789012:cluster/shared-qa-cluster"
    execution_role_arn              = "arn:aws:iam::123456789012:role/shared-execution"
    vpc_id                          = "vpc-0123456789abcdef0"
    vpc_cidr_block                  = "10.20.0.0/16"
    private_subnet_ids              = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
    database_security_group_id      = "sg-0123456789abcdef0"
    cache_security_group_id         = "sg-0123456789abcdef1"
    kafka_security_group_id         = null
    kafka_port                      = 9092
    s3_prefix_list_id               = null
    vpc_endpoint_security_group_ids = []
    alb_security_group_id           = "sg-alb"
    alb_port                        = 80
    target_group_arns = {
      "classroom-service" = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/mp-aul/1234567890"
    }
    service_dependencies            = {}
    log_retention_days              = 30
    log_kms_key_arn                 = null
    alarm_topic_arn                 = null
    ssm_prefix                      = "/mentora/staging/modulo-c"
    tags                            = { Environment = "staging" }
    task_role_arns = {
      "classroom-service" = "arn:aws:iam::123456789012:role/mentora-qa-aul"
    }
    services = {
      "classroom-service" = {
        service_code                      = "AUL"
        level                             = 1
        image                             = "123456789012.dkr.ecr.us-east-1.amazonaws.com/classroom-service:v1.0.0"
        port                              = 8080
        cpu                               = 512
        memory                            = 1024
        desired_count                     = 1
        min_count                         = 1
        max_count                         = 2
        target_cpu                        = 60
        target_memory                     = 70
        valkey_enabled                    = false
        kafka_enabled                     = false
        s3_enabled                        = false
        environment                       = {}
        secrets                           = {}
        health_check_grace_period_seconds = 60
      }
    }
  }
  assert {
    condition = (
      length(aws_vpc_security_group_egress_rule.alb_to_tasks) == 1 &&
      aws_vpc_security_group_egress_rule.alb_to_tasks["classroom-service"].security_group_id == "sg-alb" &&
      aws_vpc_security_group_egress_rule.alb_to_tasks["classroom-service"].referenced_security_group_id == "sg-task" &&
      aws_vpc_security_group_egress_rule.alb_to_tasks["classroom-service"].from_port == 8080 &&
      aws_vpc_security_group_egress_rule.alb_to_tasks["classroom-service"].to_port == 8080
    )
    error_message = "The ALB security group must have egress to every Module C task it health-checks and forwards to."
  }
}

run "opens_only_the_declared_dependency_ports" {
  command = plan
  variables {
    name_prefix                     = "test-staging-use1"
    environment                     = "staging"
    region                          = "us-east-1"
    cluster_name                    = "shared-qa-cluster"
    cluster_arn                     = "arn:aws:ecs:us-east-1:123456789012:cluster/shared-qa-cluster"
    execution_role_arn              = "arn:aws:iam::123456789012:role/shared-execution"
    vpc_id                          = "vpc-0123456789abcdef0"
    vpc_cidr_block                  = "10.20.0.0/16"
    private_subnet_ids              = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
    database_security_group_id      = "sg-0123456789abcdef0"
    cache_security_group_id         = "sg-0123456789abcdef1"
    kafka_security_group_id         = null
    kafka_port                      = 9092
    s3_prefix_list_id               = null
    vpc_endpoint_security_group_ids = []
    alb_security_group_id           = null
    target_group_arns               = {}
    eureka_security_group_id        = "sg-eureka"
    eureka_port                     = 8761
    service_dependencies            = { "classroom-service" = ["attendance-service"] }
    log_retention_days              = 30
    log_kms_key_arn                 = null
    alarm_topic_arn                 = null
    ssm_prefix                      = "/mentora/staging/modulo-c"
    tags                            = { Environment = "staging" }
    task_role_arns = {
      "classroom-service"  = "arn:aws:iam::123456789012:role/mentora-qa-aul"
      "attendance-service" = "arn:aws:iam::123456789012:role/mentora-qa-att"
    }
    services = {
      "classroom-service" = {
        service_code                      = "AUL"
        level                             = 1
        image                             = "123456789012.dkr.ecr.us-east-1.amazonaws.com/classroom-service:v1.0.0"
        port                              = 8080
        cpu                               = 512
        memory                            = 1024
        desired_count                     = 1
        min_count                         = 1
        max_count                         = 2
        target_cpu                        = 60
        target_memory                     = 70
        valkey_enabled                    = false
        kafka_enabled                     = false
        s3_enabled                        = false
        environment                       = {}
        secrets                           = {}
        health_check_grace_period_seconds = 60
      }
      "attendance-service" = {
        service_code                      = "ATT"
        level                             = 1
        image                             = "123456789012.dkr.ecr.us-east-1.amazonaws.com/attendance-service:v1.0.0"
        port                              = 8080
        cpu                               = 512
        memory                            = 1024
        desired_count                     = 1
        min_count                         = 1
        max_count                         = 2
        target_cpu                        = 60
        target_memory                     = 70
        valkey_enabled                    = false
        kafka_enabled                     = false
        s3_enabled                        = false
        environment                       = {}
        secrets                           = {}
        health_check_grace_period_seconds = 60
        extra_ports = [
          {
            name         = "grpc"
            port         = 9095
            app_protocol = "grpc"
          }
        ]
      }
    }
  }
  assert {
    condition     = length(aws_vpc_security_group_egress_rule.service_dependency) == 2
    error_message = "The dependency must open only the destination main port and its declared extra ports."
  }
  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.service_dependency) == 2
    error_message = "The destination must accept ingress only from the declared source on those ports."
  }
  assert {
    condition = (
      aws_vpc_security_group_egress_rule.service_dependency["classroom-service->attendance-service:grpc"].from_port == 9095 &&
      aws_vpc_security_group_egress_rule.service_dependency["classroom-service->attendance-service:grpc"].to_port == 9095 &&
      aws_vpc_security_group_ingress_rule.service_dependency["classroom-service->attendance-service:grpc"].from_port == 9095 &&
      aws_vpc_security_group_ingress_rule.service_dependency["classroom-service->attendance-service:grpc"].to_port == 9095
    )
    error_message = "The gRPC dependency must open TCP 9095 in both directions for the declared services."
  }
  assert {
    condition = anytrue([
      for mapping in jsondecode(aws_ecs_task_definition.service["attendance-service"].container_definitions)[0].portMappings :
      mapping.name == "grpc" && mapping.containerPort == 9095
    ])
    error_message = "An extra port must be published by the task definition so the task security group can reference it."
  }
  assert {
    condition = (
      length(aws_vpc_security_group_egress_rule.eureka) == 2 &&
      length(aws_vpc_security_group_ingress_rule.eureka) == 2 &&
      aws_vpc_security_group_egress_rule.eureka["classroom-service"].from_port == 8761 &&
      aws_vpc_security_group_egress_rule.eureka["classroom-service"].referenced_security_group_id == "sg-eureka" &&
      aws_vpc_security_group_ingress_rule.eureka["attendance-service"].security_group_id == "sg-eureka"
    )
    error_message = "Every Module C task must reach the Eureka registry security group and be accepted back on the registry port."
  }
  assert {
    condition = (
      aws_vpc_security_group_egress_rule.service_dependency["classroom-service->attendance-service:http"].from_port == 8080
    )
    error_message = "The dependency must also open the destination main port."
  }
}

run "rejects_a_service_without_a_task_role" {
  command = plan
  variables {
    name_prefix                     = "test-staging-use1"
    environment                     = "staging"
    region                          = "us-east-1"
    cluster_name                    = "shared-qa-cluster"
    cluster_arn                     = "arn:aws:ecs:us-east-1:123456789012:cluster/shared-qa-cluster"
    execution_role_arn              = "arn:aws:iam::123456789012:role/shared-execution"
    vpc_id                          = "vpc-0123456789abcdef0"
    vpc_cidr_block                  = "10.20.0.0/16"
    private_subnet_ids              = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
    database_security_group_id      = "sg-0123456789abcdef0"
    cache_security_group_id         = "sg-0123456789abcdef1"
    kafka_security_group_id         = null
    kafka_port                      = 9092
    s3_prefix_list_id               = null
    vpc_endpoint_security_group_ids = []
    alb_security_group_id           = null
    target_group_arns               = {}
    service_dependencies            = {}
    log_retention_days              = 30
    log_kms_key_arn                 = null
    alarm_topic_arn                 = null
    ssm_prefix                      = "/mentora/staging/modulo-c"
    tags                            = { Environment = "staging" }
    task_role_arns                  = {}
    services = {
      "classroom-service" = {
        service_code                      = "AUL"
        level                             = 1
        image                             = "123456789012.dkr.ecr.us-east-1.amazonaws.com/classroom-service:v1.0.0"
        port                              = 8080
        cpu                               = 512
        memory                            = 1024
        desired_count                     = 1
        min_count                         = 1
        max_count                         = 2
        target_cpu                        = 60
        target_memory                     = 70
        valkey_enabled                    = false
        kafka_enabled                     = false
        s3_enabled                        = false
        environment                       = {}
        secrets                           = {}
        health_check_grace_period_seconds = 60
      }
    }
  }
  expect_failures = [var.task_role_arns]
}
