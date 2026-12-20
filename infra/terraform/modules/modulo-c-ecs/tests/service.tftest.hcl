mock_provider "aws" {}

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
}

run "does_not_create_the_cloud_map_namespace_by_default" {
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
    condition     = length(aws_service_discovery_http_namespace.modulo_c) == 0
    error_message = "The Learner Lab denies servicediscovery:CreateHttpNamespace, so no namespace may be planned unless Service Connect is turned on."
  }
  assert {
    condition     = length(aws_ecs_service.service["classroom-service"].service_connect_configuration) == 0
    error_message = "The ECS service must not register in Service Connect while it is off."
  }
  assert {
    condition     = output.service_connect_namespace_arn == null
    error_message = "The namespace output must be null while Service Connect is off."
  }
}

run "creates_the_namespace_and_registers_the_service_when_turned_on" {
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

    service_connect_enabled = true
  }
  assert {
    condition     = length(aws_service_discovery_http_namespace.modulo_c) == 1
    error_message = "Turning Service Connect on must plan the C-owned namespace."
  }
  assert {
    condition     = length(aws_ecs_service.service["classroom-service"].service_connect_configuration) == 1
    error_message = "Turning Service Connect on must register the ECS service in it."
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

run "service_connect_can_be_replaced_by_an_internal_nlb_target_group" {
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
    extra_target_groups = {
      "attendance-service" = [{
        target_group_arn = "arn:aws:elasticloadbalancing:us-east-1:123456789012:targetgroup/mp-cxt/0123456789abcdef"
        container_port   = 9095
      }]
    }
    service_dependencies    = {}
    service_connect_enabled = false
    log_retention_days      = 30
    log_kms_key_arn         = null
    alarm_topic_arn         = null
    ssm_prefix              = "/mentora/staging/modulo-c"
    tags                    = { Environment = "staging" }
    task_role_arns = {
      "attendance-service" = "arn:aws:iam::123456789012:role/mentora-qa-att"
    }
    services = {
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
        health_check_grace_period_seconds = 240
        extra_ports = [
          { name = "grpc", port = 9095, app_protocol = "grpc" }
        ]
      }
    }
  }
  assert {
    condition     = length(aws_service_discovery_http_namespace.modulo_c) == 0 && output.service_connect_namespace_arn == null
    error_message = "Disabling Service Connect must not create a Cloud Map namespace."
  }
  assert {
    condition     = length(aws_ecs_service.service["attendance-service"].service_connect_configuration) == 0
    error_message = "Disabling Service Connect must omit the ECS Service Connect configuration."
  }
  assert {
    condition = (
      length(aws_ecs_service.service["attendance-service"].load_balancer) == 1 &&
      one([for lb in aws_ecs_service.service["attendance-service"].load_balancer : lb.container_port]) == 9095 &&
      aws_ecs_service.service["attendance-service"].health_check_grace_period_seconds == 240
    )
    error_message = "The extra NLB target group must attach the gRPC container port and keep the grace period."
  }
}
