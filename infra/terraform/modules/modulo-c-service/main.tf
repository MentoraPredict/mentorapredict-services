locals {
  service_lower    = lower(var.service)
  replicas_min     = var.level == 1 ? 3 : 2
  tags             = merge(var.tags, { servicio = var.service })
  service_role_arn = var.create_iam_role ? one(aws_iam_role.service[*].arn) : var.existing_role_arn

  kafka_enabled = var.kafka_cluster_arn != ""
  kafka_topic_arn = local.kafka_enabled ? replace(
    var.kafka_cluster_arn, ":cluster/", ":topic/"
  ) : ""
  kafka_group_arn = local.kafka_enabled && var.kafka_consumer_group_prefix != "" ? format(
    "%s/%s*", replace(var.kafka_cluster_arn, ":cluster/", ":group/"), var.kafka_consumer_group_prefix
  ) : ""
  produced_kafka_topic_arns = local.kafka_enabled ? [
    for topic in var.produced_topics : format("%s/%s", local.kafka_topic_arn, topic)
  ] : []
  read_kafka_topic_arns = local.kafka_enabled ? [
    for topic in distinct(concat(var.consumed_topics, var.lake_ingestion_topics, var.additional_kafka_read_topics)) :
    format("%s/%s", local.kafka_topic_arn, topic)
  ] : []
}
check "service_role_source" {
  assert {
    condition     = var.create_iam_role || var.existing_role_arn != null || var.environment == "production"
    error_message = "Set existing_role_arn when disabling role creation outside production."
  }
}
resource "aws_kms_key" "service" {
  description             = format("%s-modulo-c-%s", var.name_prefix, local.service_lower)
  enable_key_rotation     = true
  deletion_window_in_days = var.kms_deletion_window_in_days
  tags                    = local.tags
}
resource "aws_kms_alias" "service" {
  name          = format("alias/%s-modulo-c-%s", var.name_prefix, local.service_lower)
  target_key_id = aws_kms_key.service.key_id
}
resource "random_password" "db" {
  length  = 40
  special = false
}
resource "random_password" "db_owner" {
  length  = 40
  special = false
}
resource "aws_secretsmanager_secret" "db" {
  name                    = format("%s-%s-db", var.role_name_prefix, local.service_lower)
  description             = format("PostgreSQL runtime credentials for Module C %s", var.service_name)
  kms_key_id              = aws_kms_key.service.arn
  recovery_window_in_days = 7
  tags                    = local.tags
}
resource "aws_secretsmanager_secret_version" "db" {
  secret_id = aws_secretsmanager_secret.db.id
  secret_string = jsonencode({
    username = format("svc_%s", local.service_lower)
    password = random_password.db.result
    host     = var.db_host
    port     = var.db_port
    dbname   = var.database_name
    sslmode  = var.db_sslmode
  })
}
resource "aws_secretsmanager_secret" "db_owner" {
  name                    = format("%s-%s-db-owner", var.role_name_prefix, local.service_lower)
  description             = format("PostgreSQL migration credentials for Module C %s", var.service_name)
  kms_key_id              = aws_kms_key.service.arn
  recovery_window_in_days = 7
  tags                    = local.tags
}
resource "aws_secretsmanager_secret_version" "db_owner" {
  secret_id = aws_secretsmanager_secret.db_owner.id
  secret_string = jsonencode({
    username = format("svc_%s_owner", local.service_lower)
    password = random_password.db_owner.result
    host     = var.db_host
    port     = var.db_port
    dbname   = var.database_name
    sslmode  = var.db_sslmode
  })
}
resource "aws_secretsmanager_secret_rotation" "db" {
  count               = var.rotation_lambda_arn == null ? 0 : 1
  secret_id           = aws_secretsmanager_secret.db.id
  rotation_lambda_arn = var.rotation_lambda_arn
  rotation_rules {
    automatically_after_days = 30
  }
}
resource "aws_secretsmanager_secret_rotation" "db_owner" {
  count               = var.rotation_lambda_arn == null ? 0 : 1
  secret_id           = aws_secretsmanager_secret.db_owner.id
  rotation_lambda_arn = var.rotation_lambda_arn
  rotation_rules {
    automatically_after_days = 30
  }
}
data "aws_iam_policy_document" "assume_role" {
  count = var.create_iam_role ? 1 : 0

  statement {
    sid     = "AllowEcsTasks"
    effect  = "Allow"
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }

    condition {
      test     = "StringEquals"
      variable = "aws:SourceAccount"
      values   = [var.account_id]
    }

    condition {
      test     = "ArnLike"
      variable = "aws:SourceArn"
      values   = ["arn:aws:ecs:${var.region}:${var.account_id}:*"]
    }
  }
}
data "aws_iam_policy_document" "service" {
  count = var.create_iam_role ? 1 : 0
  statement {
    sid       = "ReadOwnDatabaseSecret"
    effect    = "Allow"
    actions   = ["secretsmanager:GetSecretValue", "secretsmanager:DescribeSecret"]
    resources = [aws_secretsmanager_secret.db.arn, aws_secretsmanager_secret.db_owner.arn]
  }
  statement {
    sid       = "DecryptModuleCData"
    effect    = "Allow"
    actions   = ["kms:Decrypt", "kms:DescribeKey", "kms:GenerateDataKey"]
    resources = [aws_kms_key.service.arn, var.data_kms_key_arn]
  }
  statement {
    sid    = "ReadModuleCParameters"
    effect = "Allow"
    actions = [
      "ssm:GetParameter",
      "ssm:GetParameters",
      "ssm:GetParametersByPath"
    ]
    resources = [
      format("arn:aws:ssm:%s:%s:parameter%s/services/%s", var.region, var.account_id, var.ssm_prefix, local.service_lower),
      format("arn:aws:ssm:%s:%s:parameter%s/services/%s/*", var.region, var.account_id, var.ssm_prefix, local.service_lower),
      format("arn:aws:ssm:%s:%s:parameter%s/rds", var.region, var.account_id, var.ssm_prefix),
      format("arn:aws:ssm:%s:%s:parameter%s/rds/*", var.region, var.account_id, var.ssm_prefix),
      format("arn:aws:ssm:%s:%s:parameter%s/valkey", var.region, var.account_id, var.ssm_prefix),
      format("arn:aws:ssm:%s:%s:parameter%s/valkey/*", var.region, var.account_id, var.ssm_prefix),
      format("arn:aws:ssm:%s:%s:parameter%s/kafka", var.region, var.account_id, var.ssm_prefix),
      format("arn:aws:ssm:%s:%s:parameter%s/kafka/*", var.region, var.account_id, var.ssm_prefix),
      format("arn:aws:ssm:%s:%s:parameter%s/kms", var.region, var.account_id, var.ssm_prefix),
      format("arn:aws:ssm:%s:%s:parameter%s/kms/*", var.region, var.account_id, var.ssm_prefix)
    ]
  }
  dynamic "statement" {
    for_each = var.valkey_enabled ? [1] : []
    content {
      sid       = "ReadValkeySecret"
      effect    = "Allow"
      actions   = ["secretsmanager:GetSecretValue", "secretsmanager:DescribeSecret"]
      resources = [var.valkey_secret_arn]
    }
  }
  dynamic "statement" {
    for_each = length(var.s3_bucket_arns) > 0 ? [1] : []
    content {
      sid       = "ListServiceBuckets"
      effect    = "Allow"
      actions   = ["s3:ListBucket", "s3:GetBucketLocation"]
      resources = var.s3_bucket_arns
    }
  }
  dynamic "statement" {
    for_each = length(var.s3_bucket_arns) > 0 ? [1] : []
    content {
      sid       = "ReadWriteServiceObjects"
      effect    = "Allow"
      actions   = ["s3:GetObject", "s3:PutObject", "s3:DeleteObject", "s3:AbortMultipartUpload"]
      resources = [for arn in var.s3_bucket_arns : format("%s/*", arn)]
    }
  }
  dynamic "statement" {
    for_each = length(var.s3_kms_key_arns) > 0 ? [1] : []
    content {
      sid       = "UseServiceBucketKeys"
      effect    = "Allow"
      actions   = ["kms:Decrypt", "kms:GenerateDataKey", "kms:DescribeKey"]
      resources = var.s3_kms_key_arns
    }
  }
  dynamic "statement" {
    for_each = local.kafka_enabled ? [1] : []
    content {
      sid       = "ConnectToKafkaCluster"
      effect    = "Allow"
      actions   = ["kafka-cluster:Connect", "kafka-cluster:DescribeCluster"]
      resources = [var.kafka_cluster_arn]
    }
  }
  dynamic "statement" {
    for_each = length(local.produced_kafka_topic_arns) > 0 ? [1] : []
    content {
      sid       = "WriteProducedKafkaTopics"
      effect    = "Allow"
      actions   = ["kafka-cluster:DescribeTopic", "kafka-cluster:WriteData"]
      resources = local.produced_kafka_topic_arns
    }
  }
  dynamic "statement" {
    for_each = length(local.read_kafka_topic_arns) > 0 ? [1] : []
    content {
      sid       = "ReadSubscribedKafkaTopics"
      effect    = "Allow"
      actions   = ["kafka-cluster:DescribeTopic", "kafka-cluster:ReadData"]
      resources = local.read_kafka_topic_arns
    }
  }
  dynamic "statement" {
    for_each = local.kafka_group_arn == "" ? [] : [1]
    content {
      sid       = "AccessOwnKafkaConsumerGroups"
      effect    = "Allow"
      actions   = ["kafka-cluster:DescribeGroup", "kafka-cluster:AlterGroup"]
      resources = [local.kafka_group_arn]
    }
  }

  source_policy_documents = var.additional_policy_json == null ? [] : [var.additional_policy_json]
}
resource "aws_iam_role" "service" {
  count              = var.create_iam_role ? 1 : 0
  name               = format("%s-%s", var.role_name_prefix, local.service_lower)
  assume_role_policy = data.aws_iam_policy_document.assume_role[0].json
  tags               = local.tags
}
resource "aws_iam_policy" "service" {
  count       = var.create_iam_role ? 1 : 0
  name        = format("%s-%s", var.role_name_prefix, local.service_lower)
  description = format("Least-privilege access for Module C %s", var.service_name)
  policy      = data.aws_iam_policy_document.service[0].json
  tags        = local.tags
}
resource "aws_iam_role_policy_attachment" "service" {
  count      = var.create_iam_role ? 1 : 0
  role       = aws_iam_role.service[0].name
  policy_arn = aws_iam_policy.service[0].arn
}
resource "aws_ssm_parameter" "role_arn" {
  count = var.create_iam_role || var.existing_role_arn != null ? 1 : 0
  name  = format("%s/services/%s/role_arn", var.ssm_prefix, local.service_lower)
  type  = "String"
  value = local.service_role_arn
  tags  = local.tags
}
resource "aws_ssm_parameter" "db_secret_arn" {
  name  = format("%s/services/%s/db_secret_arn", var.ssm_prefix, local.service_lower)
  type  = "String"
  value = aws_secretsmanager_secret.db.arn
  tags  = local.tags
}
resource "aws_ssm_parameter" "db_owner_secret_arn" {
  name  = format("%s/services/%s/db_owner_secret_arn", var.ssm_prefix, local.service_lower)
  type  = "String"
  value = aws_secretsmanager_secret.db_owner.arn
  tags  = local.tags
}
resource "aws_ssm_parameter" "database_name" {
  name  = format("%s/services/%s/database_name", var.ssm_prefix, local.service_lower)
  type  = "String"
  value = var.database_name
  tags  = local.tags
}
resource "aws_ssm_parameter" "topics" {
  name  = format("%s/services/%s/topics", var.ssm_prefix, local.service_lower)
  type  = "String"
  value = join(",", var.topics)
  tags  = local.tags
}

resource "aws_ssm_parameter" "produced_topics" {
  name  = format("%s/services/%s/produced_topics", var.ssm_prefix, local.service_lower)
  type  = "StringList"
  value = join(",", var.produced_topics)
  tags  = local.tags
}

resource "aws_ssm_parameter" "consumed_topics" {
  name  = format("%s/services/%s/consumed_topics", var.ssm_prefix, local.service_lower)
  type  = "StringList"
  value = join(",", var.consumed_topics)
  tags  = local.tags
}

resource "aws_ssm_parameter" "lake_ingestion_topics" {
  count = length(var.lake_ingestion_topics) > 0 ? 1 : 0
  name  = format("%s/services/%s/lake_ingestion_topics", var.ssm_prefix, local.service_lower)
  type  = "StringList"
  value = join(",", var.lake_ingestion_topics)
  tags  = local.tags
}
resource "aws_ssm_parameter" "level" {
  name  = format("%s/services/%s/level", var.ssm_prefix, local.service_lower)
  type  = "String"
  value = tostring(var.level)
  tags  = local.tags
}
resource "aws_ssm_parameter" "replicas_min" {
  name  = format("%s/services/%s/replicas_min", var.ssm_prefix, local.service_lower)
  type  = "String"
  value = tostring(local.replicas_min)
  tags  = local.tags
}
resource "aws_ssm_parameter" "valkey_endpoint" {
  count = var.valkey_enabled ? 1 : 0
  name  = format("%s/services/%s/valkey_endpoint", var.ssm_prefix, local.service_lower)
  type  = "String"
  value = var.valkey_endpoint
  tags  = local.tags
}
resource "aws_ssm_parameter" "kafka_bootstrap_brokers" {
  count = var.kafka_bootstrap_brokers == "" ? 0 : 1
  name  = format("%s/services/%s/kafka_bootstrap_brokers", var.ssm_prefix, local.service_lower)
  type  = "String"
  value = var.kafka_bootstrap_brokers
  tags  = local.tags
}
