mock_provider "aws" {
  # aws_iam_policy_document is a data source, so the default mock returns a random
  # string and the IAM policy resource rejects it. Return a valid empty document.
  mock_data "aws_iam_policy_document" {
    defaults = {
      json = "{}"
    }
  }
}

run "plans_one_private_fargate_service" {
  command = plan
  variables {
    name_prefix                     = "test-staging-use1"
    environment                     = "staging"
    region                          = "us-east-1"
    account_id                      = "123456789012"
    cluster_name                    = "shared-qa-cluster"
    cluster_arn                     = "arn:aws:ecs:us-east-1:123456789012:cluster/shared-qa-cluster"
    execution_role_arn               = "arn:aws:iam::123456789012:role/shared-execution"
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
    role_name_prefix                = "mentora-test"
    ssm_prefix                      = "/mentora/staging/modulo-c"
    tags                            = { Environment = "staging" }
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
        db_pool_max                       = 5
        db_secret_arn                     = "arn:aws:secretsmanager:us-east-1:123456789012:secret:classroom-db"
        db_owner_secret_arn               = "arn:aws:secretsmanager:us-east-1:123456789012:secret:classroom-db-owner"
        db_kms_key_arn                    = "arn:aws:kms:us-east-1:123456789012:key/11111111-1111-1111-1111-111111111111"
        data_kms_key_arn                  = "arn:aws:kms:us-east-1:123456789012:key/22222222-2222-2222-2222-222222222222"
        valkey_enabled                    = false
        valkey_secret_arn                 = ""
        kafka_enabled                     = false
        kafka_cluster_arn                 = ""
        kafka_topics                      = []
        kafka_additional_read_topics      = []
        kafka_consumer_group_prefix       = ""
        s3_enabled                        = false
        s3_bucket_arns                    = []
        s3_kms_key_arns                   = []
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
    condition     = length(output.task_role_arns) == 1
    error_message = "The module must create one dedicated ECS task role."
  }
}
