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
