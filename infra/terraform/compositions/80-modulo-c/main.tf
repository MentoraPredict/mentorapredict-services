module "tags" {
  source                 = "../../modules/tags"
  environment            = var.environment
  region                 = var.region
  owner                  = var.owner
  cost_center            = var.cost_center
  layer                  = var.layer
  module                 = var.module
  confidentiality        = var.confidentiality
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

check "service_role_source" {
  assert {
    condition     = var.create_service_roles || var.existing_service_role_arn != null || var.environment == "production"
    error_message = "Set existing_service_role_arn for the Learner Lab, or keep create_service_roles enabled to create per-service ECS task roles."
  }
}
check "s3_bucket_contract" {
  assert {
    condition = !var.create_service_roles || alltrue([
      for code, service in module.catalog.services :
      !service.s3_enabled || length(concat(
        var.content_bucket_arns,
        try(var.service_overrides[code].s3_bucket_arns, [])
      )) > 0
    ])
    error_message = "Every S3-enabled service requires its explicit bucket ARN."
  }
}
check "production_kafka_contract" {
  assert {
    condition     = var.environment != "production" || !var.create_service_roles || var.kafka_cluster_arn != ""
    error_message = "Production task roles require the approved MSK cluster ARN for scoped Kafka grants."
  }
}
check "production_consumer_group_contract" {
  assert {
    condition = var.environment != "production" || alltrue([
      for code, service in module.catalog.services :
      length(service.topics) == 0 && length(lookup(var.additional_kafka_read_topics, code, [])) == 0 ||
      (
        try(var.service_overrides[code].kafka_consumer_group_prefix, "") != "" &&
        !startswith(lower(try(var.service_overrides[code].kafka_consumer_group_prefix, "")), "replace")
      )
    ])
    error_message = "Production requires the exact consumer-group prefix for every Kafka-enabled service."
  }
}
check "production_high_availability_profile" {
  assert {
    condition = var.environment != "production" || (
      var.rds_multi_az &&
      var.rds_backup_retention_period == 35 &&
      var.rds_deletion_protection &&
      !var.rds_skip_final_snapshot &&
      var.valkey_num_cache_clusters >= 2 &&
      var.valkey_snapshot_retention_limit >= 35
    )
    error_message = "Production requires Multi-AZ RDS, 35-day PITR, deletion protection, final snapshot, Valkey replicas and 35-day Valkey snapshots."
  }
}

data "aws_subnet" "data" {
  for_each = toset(var.data_subnet_ids)
  id       = each.value
}
check "distinct_data_availability_zones" {
  assert {
    condition     = length(toset([for subnet in data.aws_subnet.data : subnet.availability_zone])) == length(var.data_subnet_ids)
    error_message = "Each Module C data subnet must be in a distinct availability zone."
  }
}

module "data" {
  source                             = "../../modules/modulo-c-data"
  name_prefix                        = module.tags.name_prefix
  vpc_id                             = var.vpc_id
  data_subnet_ids                    = var.data_subnet_ids
  postgres_client_security_group_ids = var.postgres_client_security_group_ids
  valkey_client_security_group_ids   = var.valkey_client_security_group_ids
  kms_deletion_window_in_days        = var.kms_deletion_window_in_days
  rds_instance_class                 = var.rds_instance_class
  rds_allocated_storage              = var.rds_allocated_storage
  rds_max_allocated_storage          = var.rds_max_allocated_storage
  rds_backup_retention_period        = var.rds_backup_retention_period
  rds_multi_az                       = var.rds_multi_az
  rds_deletion_protection            = var.rds_deletion_protection
  rds_skip_final_snapshot            = var.rds_skip_final_snapshot
  rds_master_username                = var.rds_master_username
  rds_ca_cert_identifier             = var.rds_ca_cert_identifier
  valkey_node_type                   = var.valkey_node_type
  valkey_num_cache_clusters          = var.valkey_num_cache_clusters
  valkey_engine_version              = var.valkey_engine_version
  valkey_snapshot_retention_limit    = var.valkey_snapshot_retention_limit
  kafka_bootstrap_brokers            = var.kafka_bootstrap_brokers
  ssm_prefix                         = var.ssm_prefix
  tags                               = module.tags.tags
}

# The bastion tunnels the migrations of 81 and the topics of 82 to the private endpoints.
resource "aws_vpc_security_group_egress_rule" "bastion" {
  count                        = var.bastion_security_group_id == null ? 0 : 1
  security_group_id            = var.bastion_security_group_id
  referenced_security_group_id = module.data.rds_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = 5432
  to_port                      = 5432
}

module "service" {
  for_each                     = module.catalog.services
  source                       = "../../modules/modulo-c-service"
  name_prefix                  = module.tags.name_prefix
  environment                  = var.environment
  region                       = var.region
  account_id                   = var.account_id
  service                      = each.key
  service_name                 = each.value.name
  level                        = each.value.level
  database_name                = each.value.database_name
  topics                       = each.value.topics
  produced_topics              = each.value.produced_topics
  consumed_topics              = each.value.consumed_topics
  lake_ingestion_topics        = each.value.lake_ingestion_topics
  valkey_enabled               = each.value.valkey_enabled
  role_name_prefix             = var.role_name_prefix
  db_host                      = module.data.rds_address
  db_port                      = module.data.rds_port
  valkey_endpoint              = each.value.valkey_enabled ? module.data.valkey_endpoint : ""
  valkey_secret_arn            = each.value.valkey_enabled ? module.data.valkey_secret_arn : ""
  kafka_bootstrap_brokers      = var.kafka_bootstrap_brokers
  kafka_cluster_arn            = var.kafka_cluster_arn
  kafka_consumer_group_prefix  = try(var.service_overrides[each.key].kafka_consumer_group_prefix, "")
  additional_kafka_read_topics = lookup(var.additional_kafka_read_topics, each.key, [])
  create_iam_role              = var.create_service_roles
  existing_role_arn            = var.existing_service_role_arn
  s3_bucket_arns = concat(
    each.value.s3_enabled ? var.content_bucket_arns : [],
    try(var.service_overrides[each.key].s3_bucket_arns, [])
  )
  s3_kms_key_arns = concat(
    each.value.s3_enabled ? var.content_kms_key_arns : [],
    try(var.service_overrides[each.key].s3_kms_key_arns, [])
  )
  additional_policy_json      = try(var.service_overrides[each.key].additional_policy_json, null)
  data_kms_key_arn            = module.data.kms_key_arn
  kms_deletion_window_in_days = var.kms_deletion_window_in_days
  rotation_lambda_arn         = var.rotation_lambda_arn
  ssm_prefix                  = var.ssm_prefix
  tags                        = module.tags.tags
}

resource "aws_iam_role" "backup" {
  count = var.environment == "production" ? 1 : 0
  name  = format("%s-modulo-c-backup", module.tags.name_prefix)
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "backup.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
  tags = module.tags.tags
}
resource "aws_iam_role_policy_attachment" "backup" {
  count      = var.environment == "production" ? 1 : 0
  role       = aws_iam_role.backup[0].name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSBackupServiceRolePolicyForBackup"
}
resource "aws_backup_vault" "primary" {
  count       = var.environment == "production" ? 1 : 0
  name        = format("%s-modulo-c-backup", module.tags.name_prefix)
  kms_key_arn = module.data.kms_key_arn
  tags        = module.tags.tags
}
resource "aws_backup_vault" "monthly" {
  count       = var.environment == "production" ? 1 : 0
  name        = format("%s-modulo-c-monthly", module.tags.name_prefix)
  kms_key_arn = module.data.kms_key_arn
  tags        = module.tags.tags
}
resource "aws_backup_plan" "modulo_c" {
  count = var.environment == "production" ? 1 : 0
  name  = format("%s-modulo-c-rds", module.tags.name_prefix)
  rule {
    rule_name         = "daily-rds-pitr"
    target_vault_name = aws_backup_vault.primary[0].name
    schedule          = "cron(0 4 * * ? *)"
    start_window      = 60
    completion_window = 360
    lifecycle {
      delete_after = 35
    }
  }
  rule {
    rule_name         = "monthly-rds-copy"
    target_vault_name = aws_backup_vault.primary[0].name
    schedule          = "cron(0 5 1 * ? *)"
    start_window      = 60
    completion_window = 360
    lifecycle {
      delete_after = 35
    }
    copy_action {
      destination_vault_arn = aws_backup_vault.monthly[0].arn
      lifecycle {
        delete_after = 365
      }
    }
  }
  tags = module.tags.tags
}
resource "aws_backup_selection" "modulo_c_rds" {
  count        = var.environment == "production" ? 1 : 0
  name         = format("%s-modulo-c-rds", module.tags.name_prefix)
  iam_role_arn = aws_iam_role.backup[0].arn
  plan_id      = aws_backup_plan.modulo_c[0].id
  resources    = [module.data.rds_arn]
  depends_on   = [aws_iam_role_policy_attachment.backup]
}
