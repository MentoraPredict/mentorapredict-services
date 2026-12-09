module "tags" {
  source                 = "../../modules/tags"
  environment            = var.environment
  region                 = var.region
  owner                  = var.owner
  cost_center            = var.cost_center
  layer                  = "app-modulo-c-ecs"
  module                 = "c"
  confidentiality        = "datos-personales"
  infrastructure_version = var.infrastructure_version
}
provider "aws" {
  region = var.region
  default_tags {
    tags = module.tags.tags
  }
}
module "catalog" {
  source = "../../modules/modulo-c-catalog"
}
data "aws_ecs_cluster" "shared" {
  cluster_name = var.cluster_name
}
data "aws_vpc" "shared" {
  id = var.vpc_id
}
data "terraform_remote_state" "modulo_c_data" {
  backend = "s3"
  config = {
    bucket = var.data_state_bucket
    key    = var.data_state_key
    region = var.data_state_region
  }
}
data "aws_subnet" "private" {
  for_each = toset(var.private_subnet_ids)
  id       = each.value
}
check "vpc_cidr_contract" {
  assert {
    condition     = data.aws_vpc.shared.cidr_block == var.vpc_cidr_block
    error_message = "vpc_cidr_block must match the primary CIDR of the shared VPC."
  }
}
check "private_subnet_contract" {
  assert {
    condition = (
      alltrue([for subnet in data.aws_subnet.private : subnet.vpc_id == var.vpc_id]) &&
      length(toset([for subnet in data.aws_subnet.private : subnet.availability_zone])) == length(var.private_subnet_ids)
    )
    error_message = "Application subnets must belong to the supplied VPC and use distinct availability zones."
  }
}

locals {
  enabled_catalog = {
    for code, service in module.catalog.services : code => service
    if contains(var.enabled_services, code)
  }
  ecs_services = {
    for code, service in local.enabled_catalog : service.name => {
      service_code                 = code
      level                        = service.level
      image                        = var.image_uris[code]
      port                         = var.service_profiles[code].port
      cpu                          = var.service_profiles[code].cpu
      memory                       = var.service_profiles[code].memory
      desired_count                = var.service_profiles[code].desired_count
      min_count                    = var.service_profiles[code].min_count
      max_count                    = var.service_profiles[code].max_count
      target_cpu                   = var.service_profiles[code].target_cpu
      target_memory                = var.service_profiles[code].target_memory
      db_pool_max                  = var.service_profiles[code].db_pool_max
      db_secret_arn                = data.terraform_remote_state.modulo_c_data.outputs.service_secret_arns[code]
      db_owner_secret_arn          = data.terraform_remote_state.modulo_c_data.outputs.service_owner_secret_arns[code]
      db_kms_key_arn               = data.terraform_remote_state.modulo_c_data.outputs.service_kms_key_arns[code]
      data_kms_key_arn             = data.terraform_remote_state.modulo_c_data.outputs.data_kms_key_arn
      valkey_enabled               = service.valkey_enabled
      valkey_secret_arn            = service.valkey_enabled ? data.terraform_remote_state.modulo_c_data.outputs.valkey_secret_arn : ""
      kafka_enabled                = length(service.topics) > 0 || length(lookup(var.additional_kafka_read_topics, code, [])) > 0
      kafka_cluster_arn            = var.kafka_cluster_arn
      kafka_topics                 = service.topics
      kafka_additional_read_topics = lookup(var.additional_kafka_read_topics, code, [])
      kafka_consumer_group_prefix  = try(var.service_profiles[code].kafka_consumer_group_prefix, "")
      s3_enabled                   = service.s3_enabled
      s3_bucket_arns               = length(try(var.service_profiles[code].s3_bucket_arns, [])) > 0 ? var.service_profiles[code].s3_bucket_arns : (service.s3_enabled ? var.content_bucket_arns : [])
      s3_kms_key_arns              = length(try(var.service_profiles[code].s3_kms_key_arns, [])) > 0 ? var.service_profiles[code].s3_kms_key_arns : (service.s3_enabled ? var.content_kms_key_arns : [])
      additional_policy_json       = try(var.service_profiles[code].additional_policy_json, null)
      environment = merge(
        {
          AWS_REGION          = var.region
          MENTORA_ENVIRONMENT = var.environment
          DB_URL = format(
            "jdbc:postgresql://%s:%s/%s?sslmode=require",
            data.terraform_remote_state.modulo_c_data.outputs.rds_address,
            data.terraform_remote_state.modulo_c_data.outputs.rds_port,
            service.database_name
          )
          DB_MIGRATION_URL = format(
            "jdbc:postgresql://%s:%s/%s?sslmode=require",
            data.terraform_remote_state.modulo_c_data.outputs.rds_address,
            data.terraform_remote_state.modulo_c_data.outputs.rds_port,
            service.database_name
          )
          DB_POOL_MAX                                = tostring(var.service_profiles[code].db_pool_max)
          SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE = tostring(var.service_profiles[code].db_pool_max)
        },
        service.valkey_enabled ? {
          SPRING_DATA_REDIS_HOST        = data.terraform_remote_state.modulo_c_data.outputs.valkey_endpoint
          SPRING_DATA_REDIS_PORT        = tostring(data.terraform_remote_state.modulo_c_data.outputs.valkey_port)
          SPRING_DATA_REDIS_SSL_ENABLED = "true"
        } : {},
        length(service.topics) > 0 || length(lookup(var.additional_kafka_read_topics, code, [])) > 0 ? {
          KAFKA_BOOTSTRAP_SERVERS                                    = var.kafka_bootstrap_brokers
          SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL                  = var.environment == "production" ? "SASL_SSL" : "PLAINTEXT"
          SPRING_KAFKA_PROPERTIES_SASL_MECHANISM                     = var.environment == "production" ? "AWS_MSK_IAM" : ""
          SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG                   = var.environment == "production" ? "software.amazon.msk.auth.iam.client.callback.handler.class required;" : ""
          SPRING_KAFKA_PROPERTIES_SASL_CLIENT_CALLBACK_HANDLER_CLASS = var.environment == "production" ? "software.amazon.msk.auth.iam.client.callback.handler.class" : ""
        } : {},
        var.common_environment,
        try(var.service_profiles[code].environment, {})
      )
      secrets = merge(
        {
          DB_USER               = format("%s:username::", data.terraform_remote_state.modulo_c_data.outputs.service_secret_arns[code])
          DB_PASSWORD           = format("%s:password::", data.terraform_remote_state.modulo_c_data.outputs.service_secret_arns[code])
          DB_MIGRATION_USER     = format("%s:username::", data.terraform_remote_state.modulo_c_data.outputs.service_owner_secret_arns[code])
          DB_MIGRATION_PASSWORD = format("%s:password::", data.terraform_remote_state.modulo_c_data.outputs.service_owner_secret_arns[code])
        },
        service.valkey_enabled ? {
          SPRING_DATA_REDIS_PASSWORD = format("%s:auth_token::", data.terraform_remote_state.modulo_c_data.outputs.valkey_secret_arn)
        } : {},
        try(var.service_profiles[code].secrets, {})
      )
      health_check_grace_period_seconds = try(var.service_profiles[code].health_check_grace_period_seconds, 60)
    }
  }
}

check "production_requires_full_catalogue" {
  assert {
    condition = var.environment != "production" || (
      length(setsubtract(toset(keys(module.catalog.services)), var.enabled_services)) == 0 &&
      length(setsubtract(var.enabled_services, toset(keys(module.catalog.services)))) == 0
    )
    error_message = "Production must include all ten services from the Module C catalogue."
  }
}
check "profiles_match_enabled_services" {
  assert {
    condition = (
      length(setsubtract(var.enabled_services, toset(keys(var.service_profiles)))) == 0 &&
      length(setsubtract(toset(keys(var.service_profiles)), var.enabled_services)) == 0 &&
      length(setsubtract(var.enabled_services, toset(keys(var.image_uris)))) == 0 &&
      length(setsubtract(toset(keys(var.image_uris)), var.enabled_services)) == 0
    )
    error_message = "image_uris and service_profiles must have exactly one entry for each enabled service."
  }
}
check "database_connection_budget" {
  assert {
    condition     = sum([for profile in values(var.service_profiles) : profile.db_pool_max]) <= var.database_max_connections
    error_message = "The sum of service Hikari pool maxima exceeds database_max_connections."
  }
}
check "production_broker_contract" {
  assert {
    condition = var.environment != "production" || (
      var.kafka_bootstrap_brokers != "" &&
      var.kafka_cluster_arn != "" &&
      var.kafka_security_group_id != null
    )
    error_message = "Production requires approved MSK TLS/IAM bootstrap servers, cluster ARN and broker security group."
  }
}
check "production_consumer_group_contract" {
  assert {
    condition = var.environment != "production" || alltrue([
      for code, service in local.enabled_catalog :
      length(service.topics) == 0 && length(lookup(var.additional_kafka_read_topics, code, [])) == 0 ||
      (
        try(var.service_profiles[code].kafka_consumer_group_prefix, "") != "" &&
        !startswith(lower(try(var.service_profiles[code].kafka_consumer_group_prefix, "")), "replace")
      )
    ])
    error_message = "Production requires the exact consumer-group prefix for every Kafka-enabled service."
  }
}
check "production_public_route_contract" {
  assert {
    condition     = var.environment != "production" || lookup(var.target_group_arns, "classroom-service", "") != ""
    error_message = "Production classroom-service must attach the approved existing shared-ALB target group."
  }
}
check "s3_bucket_contract" {
  assert {
    condition = alltrue([
      for name, service in local.ecs_services :
      !service.s3_enabled || length(service.s3_bucket_arns) > 0
    ])
    error_message = "Every S3-enabled service requires its explicit bucket ARN."
  }
}

module "ecs" {
  source                          = "../../modules/modulo-c-ecs"
  name_prefix                     = module.tags.name_prefix
  environment                     = var.environment
  region                          = var.region
  account_id                      = var.account_id
  cluster_name                    = data.aws_ecs_cluster.shared.cluster_name
  cluster_arn                     = data.aws_ecs_cluster.shared.arn
  execution_role_arn              = var.execution_role_arn
  vpc_id                          = var.vpc_id
  vpc_cidr_block                  = var.vpc_cidr_block
  private_subnet_ids              = var.private_subnet_ids
  database_security_group_id      = data.terraform_remote_state.modulo_c_data.outputs.rds_security_group_id
  cache_security_group_id         = data.terraform_remote_state.modulo_c_data.outputs.valkey_security_group_id
  kafka_security_group_id         = var.kafka_security_group_id
  kafka_port                      = var.kafka_port
  s3_prefix_list_id               = var.s3_prefix_list_id
  vpc_endpoint_security_group_ids = var.vpc_endpoint_security_group_ids
  alb_security_group_id           = var.alb_security_group_id
  target_group_arns               = var.target_group_arns
  service_dependencies            = var.service_dependencies
  log_retention_days              = var.log_retention_days
  log_kms_key_arn                 = var.log_kms_key_arn
  alarm_topic_arn                 = var.alarm_topic_arn
  role_name_prefix                = var.role_name_prefix
  ssm_prefix                      = var.ssm_prefix
  services                        = local.ecs_services
  tags                            = module.tags.tags
}
