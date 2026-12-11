locals {
  fargate_memory_by_cpu = {
    "256"  = [512, 1024, 2048]
    "512"  = [1024, 2048, 3072, 4096]
    "1024" = [2048, 3072, 4096, 5120, 6144, 7168, 8192]
    "2048" = [4096, 5120, 6144, 7168, 8192, 9216, 10240, 11264, 12288, 13312, 14336, 15360, 16384]
    "4096" = [8192, 9216, 10240, 11264, 12288, 13312, 14336, 15360, 16384, 17408, 18432, 19456, 20480, 21504, 22528, 23552, 24576, 25600, 26624, 27648, 28672, 29696, 30720]
  }
  kafka_topic_arns = {
    for name, service in var.services : name =>
    service.kafka_cluster_arn == "" ? [] : [
      for topic in service.kafka_topics :
      format("%s/%s", replace(service.kafka_cluster_arn, ":cluster/", ":topic/"), topic)
    ]
  }
  kafka_additional_read_topic_arns = {
    for name, service in var.services : name =>
    service.kafka_cluster_arn == "" ? [] : [
      for topic in service.kafka_additional_read_topics :
      format("%s/%s", replace(service.kafka_cluster_arn, ":cluster/", ":topic/"), topic)
    ]
  }
  kafka_group_arns = {
    for name, service in var.services : name =>
    service.kafka_cluster_arn == "" || service.kafka_consumer_group_prefix == "" ? [] : [
      format("%s/%s*", replace(service.kafka_cluster_arn, ":cluster/", ":group/"), service.kafka_consumer_group_prefix)
    ]
  }
  service_mesh_pairs = {
    for pair in flatten([
      for source, destinations in var.service_dependencies : [
        for destination in destinations : {
          key         = format("%s-%s", source, destination)
          source      = source
          destination = destination
        }
      ]
    ]) : pair.key => pair
  }
  endpoint_pairs = {
    for pair in flatten([
      for service_name, service in var.services : [
        for endpoint_index, endpoint_sg in var.vpc_endpoint_security_group_ids : {
          key          = format("%s-%s", service_name, endpoint_index)
          service_name = service_name
          endpoint_sg  = endpoint_sg
        }
      ]
    ]) : pair.key => pair
  }
  target_groups = {
    for service_name, target_group_arn in var.target_group_arns :
    service_name => target_group_arn
    if contains(keys(var.services), service_name)
  }
}

check "fargate_task_sizes" {
  assert {
    condition = alltrue([
      for service in values(var.services) :
      contains(lookup(local.fargate_memory_by_cpu, tostring(service.cpu), []), service.memory)
    ])
    error_message = "Each CPU/memory pair must be supported by AWS Fargate."
  }
}
check "kafka_contract" {
  assert {
    condition     = !anytrue([for service in values(var.services) : service.kafka_enabled]) || var.kafka_security_group_id != null
    error_message = "A Kafka security group is required when an enabled service has topics."
  }
}
check "s3_contract" {
  assert {
    condition = alltrue([
      for service in values(var.services) :
      !service.s3_enabled || (var.s3_prefix_list_id != null && length(service.s3_bucket_arns) > 0)
    ])
    error_message = "Every S3-enabled service requires its bucket ARN and the shared S3 gateway endpoint prefix list."
  }
}
check "alb_contract" {
  assert {
    condition     = length(var.target_group_arns) == 0 || var.alb_security_group_id != null
    error_message = "An ALB security group is required when attaching an existing target group."
  }
}
check "service_dependency_contract" {
  assert {
    condition = alltrue([
      for source, destinations in var.service_dependencies :
      contains(keys(var.services), source) &&
      alltrue([for destination in destinations : contains(keys(var.services), destination)])
    ])
    error_message = "service_dependencies must reference only enabled Module C services."
  }
}

resource "aws_security_group" "task" {
  for_each    = var.services
  name        = format("%s-%s-tasks", var.name_prefix, each.key)
  description = format("Private task security group for Module C %s.", each.key)
  vpc_id      = var.vpc_id
  egress      = []
  tags = merge(var.tags, {
    Name     = format("%s-%s-tasks", var.name_prefix, each.key)
    servicio = each.value.service_code
  })
}
resource "aws_vpc_security_group_egress_rule" "dns_udp" {
  for_each          = var.services
  security_group_id = aws_security_group.task[each.key].id
  cidr_ipv4         = var.vpc_cidr_block
  ip_protocol       = "udp"
  from_port         = 53
  to_port           = 53
  description       = "VPC DNS resolver UDP access for Module C tasks."
}
resource "aws_vpc_security_group_egress_rule" "dns_tcp" {
  for_each          = var.services
  security_group_id = aws_security_group.task[each.key].id
  cidr_ipv4         = var.vpc_cidr_block
  ip_protocol       = "tcp"
  from_port         = 53
  to_port           = 53
  description       = "VPC DNS resolver TCP access for Module C tasks."
}
resource "aws_vpc_security_group_egress_rule" "database" {
  for_each                     = var.services
  security_group_id            = aws_security_group.task[each.key].id
  referenced_security_group_id = var.database_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = var.database_port
  to_port                      = var.database_port
  description                  = format("PostgreSQL access for %s.", each.key)
}
resource "aws_vpc_security_group_ingress_rule" "database" {
  for_each                     = var.services
  security_group_id            = var.database_security_group_id
  referenced_security_group_id = aws_security_group.task[each.key].id
  ip_protocol                  = "tcp"
  from_port                    = var.database_port
  to_port                      = var.database_port
  description                  = format("Allow PostgreSQL access from %s.", each.key)
}
resource "aws_vpc_security_group_egress_rule" "valkey" {
  for_each                     = { for name, service in var.services : name => service if service.valkey_enabled }
  security_group_id            = aws_security_group.task[each.key].id
  referenced_security_group_id = var.cache_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = var.cache_port
  to_port                      = var.cache_port
  description                  = format("Valkey TLS access for %s.", each.key)
}
resource "aws_vpc_security_group_ingress_rule" "valkey" {
  for_each                     = { for name, service in var.services : name => service if service.valkey_enabled }
  security_group_id            = var.cache_security_group_id
  referenced_security_group_id = aws_security_group.task[each.key].id
  ip_protocol                  = "tcp"
  from_port                    = var.cache_port
  to_port                      = var.cache_port
  description                  = format("Allow Valkey access from %s.", each.key)
}
resource "aws_vpc_security_group_egress_rule" "kafka" {
  for_each                     = { for name, service in var.services : name => service if service.kafka_enabled }
  security_group_id            = aws_security_group.task[each.key].id
  referenced_security_group_id = var.kafka_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = var.kafka_port
  to_port                      = var.kafka_port
  description                  = format("Kafka access for %s.", each.key)
}
resource "aws_vpc_security_group_egress_rule" "s3" {
  for_each          = { for name, service in var.services : name => service if service.s3_enabled }
  security_group_id = aws_security_group.task[each.key].id
  prefix_list_id    = var.s3_prefix_list_id
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
  description       = format("S3 gateway endpoint access for %s.", each.key)
}
resource "aws_vpc_security_group_egress_rule" "vpc_endpoint" {
  for_each                     = local.endpoint_pairs
  security_group_id            = aws_security_group.task[each.value.service_name].id
  referenced_security_group_id = each.value.endpoint_sg
  ip_protocol                  = "tcp"
  from_port                    = 443
  to_port                      = 443
  description                  = format("Private AWS API endpoint access for %s.", each.value.service_name)
}
resource "aws_vpc_security_group_ingress_rule" "alb" {
  for_each                     = local.target_groups
  security_group_id            = aws_security_group.task[each.key].id
  referenced_security_group_id = var.alb_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = var.services[each.key].port
  to_port                      = var.services[each.key].port
  description                  = format("Allow traffic from the shared ALB to %s.", each.key)
}
resource "aws_vpc_security_group_egress_rule" "service_mesh" {
  for_each                     = local.service_mesh_pairs
  security_group_id            = aws_security_group.task[each.value.source].id
  referenced_security_group_id = aws_security_group.task[each.value.destination].id
  ip_protocol                  = "tcp"
  from_port                    = var.services[each.value.destination].port
  to_port                      = var.services[each.value.destination].port
  description                  = format("%s to %s over ECS Service Connect.", each.value.source, each.value.destination)
}
resource "aws_vpc_security_group_ingress_rule" "service_mesh" {
  for_each                     = local.service_mesh_pairs
  security_group_id            = aws_security_group.task[each.value.destination].id
  referenced_security_group_id = aws_security_group.task[each.value.source].id
  ip_protocol                  = "tcp"
  from_port                    = var.services[each.value.destination].port
  to_port                      = var.services[each.value.destination].port
  description                  = format("Allow %s to reach %s.", each.value.source, each.value.destination)
}

resource "aws_iam_role" "task" {
  for_each = var.services
  name     = format("%s-%s-task", var.role_name_prefix, lower(each.value.service_code))
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid       = "EcsTasksAssumeRole"
      Effect    = "Allow"
      Principal = { Service = "ecs-tasks.amazonaws.com" }
      Action    = "sts:AssumeRole"
      Condition = {
        StringEquals = { "aws:SourceAccount" = var.account_id }
        ArnLike      = { "aws:SourceArn" = format("arn:aws:ecs:%s:%s:*", var.region, var.account_id) }
      }
    }]
  })
  tags = merge(var.tags, { servicio = each.value.service_code, workload = "ecs-task" })
}

data "aws_iam_policy_document" "task" {
  for_each = var.services
  statement {
    sid       = "ReadOwnRuntimeDatabaseSecret"
    effect    = "Allow"
    actions   = ["secretsmanager:GetSecretValue", "secretsmanager:DescribeSecret"]
    resources = [each.value.db_secret_arn]
  }
  statement {
    sid       = "ReadOwnMigrationDatabaseSecret"
    effect    = "Allow"
    actions   = ["secretsmanager:GetSecretValue", "secretsmanager:DescribeSecret"]
    resources = [each.value.db_owner_secret_arn]
  }
  dynamic "statement" {
    for_each = each.value.valkey_enabled ? [1] : []
    content {
      sid       = "ReadValkeySecret"
      effect    = "Allow"
      actions   = ["secretsmanager:GetSecretValue", "secretsmanager:DescribeSecret"]
      resources = [each.value.valkey_secret_arn]
    }
  }
  statement {
    sid     = "DecryptOwnSecrets"
    effect  = "Allow"
    actions = ["kms:Decrypt", "kms:DescribeKey", "kms:GenerateDataKey"]
    resources = concat(
      [each.value.db_kms_key_arn],
      each.value.valkey_enabled ? [each.value.data_kms_key_arn] : []
    )
    condition {
      test     = "StringEquals"
      variable = "kms:ViaService"
      values   = [format("secretsmanager.%s.amazonaws.com", var.region)]
    }
  }
  statement {
    sid     = "ReadOwnAndSharedParameters"
    effect  = "Allow"
    actions = ["ssm:GetParameter", "ssm:GetParameters", "ssm:GetParametersByPath"]
    resources = concat(
      [
        format("arn:aws:ssm:%s:%s:parameter%s/services/%s", var.region, var.account_id, var.ssm_prefix, lower(each.value.service_code)),
        format("arn:aws:ssm:%s:%s:parameter%s/services/%s/*", var.region, var.account_id, var.ssm_prefix, lower(each.value.service_code)),
        format("arn:aws:ssm:%s:%s:parameter%s/rds", var.region, var.account_id, var.ssm_prefix),
        format("arn:aws:ssm:%s:%s:parameter%s/rds/*", var.region, var.account_id, var.ssm_prefix),
        format("arn:aws:ssm:%s:%s:parameter%s/kafka", var.region, var.account_id, var.ssm_prefix),
        format("arn:aws:ssm:%s:%s:parameter%s/kafka/*", var.region, var.account_id, var.ssm_prefix)
      ],
      each.value.valkey_enabled ? [
        format("arn:aws:ssm:%s:%s:parameter%s/valkey", var.region, var.account_id, var.ssm_prefix),
        format("arn:aws:ssm:%s:%s:parameter%s/valkey/*", var.region, var.account_id, var.ssm_prefix)
      ] : []
    )
  }
  dynamic "statement" {
    for_each = each.value.kafka_enabled && each.value.kafka_cluster_arn != "" ? [1] : []
    content {
      sid       = "ConnectToKafkaCluster"
      effect    = "Allow"
      actions   = ["kafka-cluster:Connect", "kafka-cluster:DescribeCluster"]
      resources = [each.value.kafka_cluster_arn]
    }
  }
  dynamic "statement" {
    for_each = each.value.kafka_enabled && length(local.kafka_topic_arns[each.key]) > 0 ? [1] : []
    content {
      sid       = "AccessOwnedKafkaTopics"
      effect    = "Allow"
      actions   = ["kafka-cluster:DescribeTopic", "kafka-cluster:ReadData", "kafka-cluster:WriteData"]
      resources = local.kafka_topic_arns[each.key]
    }
  }
  dynamic "statement" {
    for_each = each.value.kafka_enabled && length(local.kafka_additional_read_topic_arns[each.key]) > 0 ? [1] : []
    content {
      sid       = "ReadUpstreamKafkaTopics"
      effect    = "Allow"
      actions   = ["kafka-cluster:DescribeTopic", "kafka-cluster:ReadData"]
      resources = local.kafka_additional_read_topic_arns[each.key]
    }
  }
  dynamic "statement" {
    for_each = each.value.kafka_enabled && length(local.kafka_group_arns[each.key]) > 0 ? [1] : []
    content {
      sid       = "AccessOwnKafkaConsumerGroups"
      effect    = "Allow"
      actions   = ["kafka-cluster:DescribeGroup", "kafka-cluster:AlterGroup"]
      resources = local.kafka_group_arns[each.key]
    }
  }
  dynamic "statement" {
    for_each = each.value.s3_enabled && length(each.value.s3_bucket_arns) > 0 ? [1] : []
    content {
      sid       = "ListOwnContentBuckets"
      effect    = "Allow"
      actions   = ["s3:ListBucket", "s3:GetBucketLocation"]
      resources = each.value.s3_bucket_arns
    }
  }
  dynamic "statement" {
    for_each = each.value.s3_enabled && length(each.value.s3_bucket_arns) > 0 ? [1] : []
    content {
      sid       = "ReadWriteOwnContentObjects"
      effect    = "Allow"
      actions   = ["s3:GetObject", "s3:PutObject", "s3:DeleteObject", "s3:AbortMultipartUpload"]
      resources = [for arn in each.value.s3_bucket_arns : format("%s/*", arn)]
    }
  }
  dynamic "statement" {
    for_each = each.value.s3_enabled && length(each.value.s3_kms_key_arns) > 0 ? [1] : []
    content {
      sid       = "UseOwnContentKeys"
      effect    = "Allow"
      actions   = ["kms:Decrypt", "kms:GenerateDataKey", "kms:DescribeKey"]
      resources = each.value.s3_kms_key_arns
    }
  }
  source_policy_documents = each.value.additional_policy_json == null ? [] : [each.value.additional_policy_json]
}

resource "aws_iam_role_policy" "task" {
  for_each = var.services
  name     = format("%s-%s-task", var.role_name_prefix, lower(each.value.service_code))
  role     = aws_iam_role.task[each.key].id
  policy   = data.aws_iam_policy_document.task[each.key].json
}

resource "aws_cloudwatch_log_group" "service" {
  for_each          = var.services
  name              = format("/%s/mentorapredict/modulo-c/%s", var.environment, each.key)
  retention_in_days = var.log_retention_days
  kms_key_id        = var.log_kms_key_arn
  tags              = merge(var.tags, { servicio = each.value.service_code })
}

resource "aws_ecs_task_definition" "service" {
  for_each                 = var.services
  family                   = format("%s-%s", var.name_prefix, each.key)
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = tostring(each.value.cpu)
  memory                   = tostring(each.value.memory)
  execution_role_arn       = var.execution_role_arn
  task_role_arn            = aws_iam_role.task[each.key].arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }
  container_definitions = jsonencode([{
    name      = each.key
    image     = each.value.image
    essential = true
    cpu       = each.value.cpu
    memory    = each.value.memory
    portMappings = [{
      name          = "http"
      containerPort = each.value.port
      hostPort      = each.value.port
      protocol      = "tcp"
      appProtocol   = "http"
    }]
    environment = [for key, value in each.value.environment : { name = key, value = value }]
    secrets     = [for key, value in each.value.secrets : { name = key, valueFrom = value }]
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.service[each.key].name
        awslogs-region        = var.region
        awslogs-stream-prefix = "ecs"
      }
    }
  }])
  tags = merge(var.tags, { servicio = each.value.service_code })
  lifecycle { create_before_destroy = true }
}

resource "aws_service_discovery_http_namespace" "modulo_c" {
  name        = format("%s-modulo-c", var.name_prefix)
  description = format("Private ECS Service Connect namespace for Module C %s.", var.environment)
  tags        = var.tags
}

resource "aws_ecs_service" "service" {
  for_each         = var.services
  name             = format("%s-%s", var.name_prefix, each.key)
  cluster          = var.cluster_arn
  task_definition  = aws_ecs_task_definition.service[each.key].arn
  launch_type      = "FARGATE"
  platform_version = "LATEST"
  desired_count    = each.value.desired_count

  enable_ecs_managed_tags            = true
  propagate_tags                     = "SERVICE"
  enable_execute_command             = false
  deployment_minimum_healthy_percent = 100
  deployment_maximum_percent         = 200
  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }
  network_configuration {
    subnets          = var.private_subnet_ids
    security_groups  = [aws_security_group.task[each.key].id]
    assign_public_ip = false
  }
  service_connect_configuration {
    enabled   = true
    namespace = aws_service_discovery_http_namespace.modulo_c.arn
    service {
      port_name      = "http"
      discovery_name = each.key
      client_alias {
        dns_name = each.key
        port     = each.value.port
      }
    }
  }
  dynamic "load_balancer" {
    for_each = lookup(var.target_group_arns, each.key, null) == null ? [] : [var.target_group_arns[each.key]]
    content {
      target_group_arn = load_balancer.value
      container_name   = each.key
      container_port   = each.value.port
    }
  }
  health_check_grace_period_seconds = lookup(var.target_group_arns, each.key, null) == null ? null : each.value.health_check_grace_period_seconds
  tags                              = merge(var.tags, { servicio = each.value.service_code })
  depends_on                        = [aws_iam_role_policy.task, aws_vpc_security_group_ingress_rule.database]
  lifecycle { ignore_changes = [desired_count] }
}

resource "aws_appautoscaling_target" "service" {
  for_each           = var.services
  max_capacity       = each.value.max_count
  min_capacity       = each.value.min_count
  resource_id        = format("service/%s/%s", var.cluster_name, aws_ecs_service.service[each.key].name)
  scalable_dimension = "ecs:service:DesiredCount"
  service_namespace  = "ecs"
}
resource "aws_appautoscaling_policy" "cpu" {
  for_each           = var.services
  name               = format("%s-%s-cpu", var.name_prefix, each.key)
  policy_type        = "TargetTrackingScaling"
  resource_id        = aws_appautoscaling_target.service[each.key].resource_id
  scalable_dimension = aws_appautoscaling_target.service[each.key].scalable_dimension
  service_namespace  = aws_appautoscaling_target.service[each.key].service_namespace
  target_tracking_scaling_policy_configuration {
    target_value       = each.value.target_cpu
    scale_in_cooldown  = 300
    scale_out_cooldown = 60
    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageCPUUtilization"
    }
  }
}
resource "aws_appautoscaling_policy" "memory" {
  for_each           = var.services
  name               = format("%s-%s-memory", var.name_prefix, each.key)
  policy_type        = "TargetTrackingScaling"
  resource_id        = aws_appautoscaling_target.service[each.key].resource_id
  scalable_dimension = aws_appautoscaling_target.service[each.key].scalable_dimension
  service_namespace  = aws_appautoscaling_target.service[each.key].service_namespace
  target_tracking_scaling_policy_configuration {
    target_value       = each.value.target_memory
    scale_in_cooldown  = 300
    scale_out_cooldown = 60
    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageMemoryUtilization"
    }
  }
}
resource "aws_cloudwatch_metric_alarm" "below_minimum_tasks" {
  for_each            = var.services
  alarm_name          = format("%s-%s-below-minimum-tasks", var.name_prefix, each.key)
  alarm_description   = format("Running task count for %s is below its configured minimum.", each.key)
  namespace           = "AWS/ECS"
  metric_name         = "RunningTaskCount"
  statistic           = "Average"
  period              = 60
  evaluation_periods  = 2
  threshold           = each.value.min_count
  comparison_operator = "LessThanThreshold"
  treat_missing_data  = "breaching"
  dimensions = {
    ClusterName = var.cluster_name
    ServiceName = aws_ecs_service.service[each.key].name
  }
  alarm_actions = var.alarm_topic_arn == null ? [] : [var.alarm_topic_arn]
  ok_actions    = var.alarm_topic_arn == null ? [] : [var.alarm_topic_arn]
  tags          = merge(var.tags, { servicio = each.value.service_code })
}
