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
      service_code   = code
      level          = service.level
      image          = var.image_uris[code]
      port           = var.service_profiles[code].port
      cpu            = var.service_profiles[code].cpu
      memory         = var.service_profiles[code].memory
      desired_count  = var.service_profiles[code].desired_count
      min_count      = var.service_profiles[code].min_count
      max_count      = var.service_profiles[code].max_count
      target_cpu     = var.service_profiles[code].target_cpu
      target_memory  = var.service_profiles[code].target_memory
      extra_ports    = var.service_profiles[code].extra_ports
      valkey_enabled = service.valkey_enabled
      kafka_enabled  = length(service.topics) > 0 || length(lookup(var.additional_kafka_read_topics, code, [])) > 0
      s3_enabled     = service.s3_enabled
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
          SPRING_DATA_REDIS_PORT        = tostring(coalesce(try(data.terraform_remote_state.modulo_c_data.outputs.valkey_port, null), 6379))
          SPRING_DATA_REDIS_SSL_ENABLED = "true"
        } : {},
        length(service.topics) > 0 || length(lookup(var.additional_kafka_read_topics, code, [])) > 0 ? merge(
          {
            KAFKA_BOOTSTRAP_SERVERS                   = var.kafka_bootstrap_brokers
            SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL = var.environment == "production" ? "SASL_SSL" : "PLAINTEXT"
          },
          # Outside production the properties are not defined at all: an empty value reaches Kafka as
          # an empty class name and the producer or the listener fails to start.
          var.environment == "production" ? {
            SPRING_KAFKA_PROPERTIES_SASL_MECHANISM                     = "AWS_MSK_IAM"
            SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG                   = "software.amazon.msk.auth.iam.client.callback.handler.class required;"
            SPRING_KAFKA_PROPERTIES_SASL_CLIENT_CALLBACK_HANDLER_CLASS = "software.amazon.msk.auth.iam.client.callback.handler.class"
          } : {}
        ) : {},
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
        # classroom-service checks each request with a token against the state in the Valkey of
        # identity-service.
        service.name == "classroom-service" ? {
          AUL_AUTHORIZATION_VALKEY_URL = format("%s:url::", var.authorization_valkey_secret_arn)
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
check "production_public_route_contract" {
  assert {
    condition     = var.environment != "production" || lookup(var.target_group_arns, "classroom-service", "") != ""
    error_message = "Production classroom-service must attach the approved existing shared-ALB target group."
  }
}

locals {
  # classroom-service publishes the REST facade of AUL and forwards attendance calls over gRPC.
  aul_target_groups = var.alb_listener_arn == null ? {} : {
    "classroom-service" = aws_lb_target_group.aul[0].arn
  }
  target_group_arns = merge(var.target_group_arns, local.aul_target_groups)
}

resource "aws_lb_target_group" "aul" {
  count       = var.alb_listener_arn == null ? 0 : 1
  name_prefix = "mp-aul"
  port        = try(var.service_profiles["AUL"].port, 8080)
  protocol    = "HTTP"
  target_type = "ip"
  vpc_id      = var.vpc_id
  health_check {
    enabled = true
    path    = "/actuator/health/readiness"
    matcher = "200-399"
  }
  lifecycle {
    create_before_destroy = true
  }
  tags = module.tags.tags
}

resource "aws_lb_listener_rule" "aul_classrooms" {
  count        = var.alb_listener_arn == null ? 0 : 1
  listener_arn = var.alb_listener_arn
  priority     = 1
  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.aul[0].arn
  }
  condition {
    path_pattern {
      values = ["/v1/aulas*", "/v1/calendario-del-aula*", "/v1/paralelos*",
      "/v1/pases-de-lista*"]
    }
  }
}

resource "aws_lb_listener_rule" "aul_attendance" {
  count        = var.alb_listener_arn == null ? 0 : 1
  listener_arn = var.alb_listener_arn
  priority     = 2
  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.aul[0].arn
  }
  condition {
    path_pattern {
      values = ["/v1/asistencias*", "/v1/justificaciones*", "/v1/reglas-de-inasistencia*",
      "/v1/resumenes-de-asistencia*"]
    }
  }
}

module "ecs" {
  source                          = "../../modules/modulo-c-ecs"
  name_prefix                     = module.tags.name_prefix
  environment                     = var.environment
  region                          = var.region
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
  alb_port                        = var.alb_port
  eureka_security_group_id        = var.eureka_security_group_id
  eureka_port                     = var.eureka_port
  authorization_state = {
    security_group_id = var.authorization_valkey_security_group_id
    services          = ["classroom-service"]
  }
  target_group_arns               = local.target_group_arns
  service_dependencies            = var.service_dependencies
  log_retention_days              = var.log_retention_days
  log_kms_key_arn                 = var.log_kms_key_arn
  alarm_topic_arn                 = var.alarm_topic_arn
  ssm_prefix                      = var.ssm_prefix
  task_role_arns = {
    for code, service in local.enabled_catalog :
    service.name => data.terraform_remote_state.modulo_c_data.outputs.service_role_arns[code]
  }
  services = local.ecs_services
  tags     = module.tags.tags
}
