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
  # Learner Lab denies servicediscovery:CreateHttpNamespace. Without Service Connect, the
  # dependencies that use an extra port (classroom-service to attendance-service over gRPC) go
  # through an internal C-owned NLB.
  nlb_extra_ports = {
    for item in flatten([
      for code, service in local.enabled_catalog : [
        for extra in var.service_profiles[code].extra_ports : {
          service_name = service.name
          name         = extra.name
          port         = extra.port
        }
      ]
    ]) : "${item.service_name}-${item.name}" => item
    if !var.service_connect_enabled && contains(flatten(values(var.service_dependencies)), item.service_name)
  }
  nlb_dependency_ports = {
    for pair in flatten(flatten([
      for source, destinations in var.service_dependencies : [
        for destination in destinations : [
          for item in [for value in values(local.nlb_extra_ports) : value if value.service_name == destination] : {
            key         = format("%s-%s-%s", source, destination, item.name)
            source      = source
            destination = destination
            port        = item.port
          }
        ]
      ]
    ])) : pair.key => pair
  }
  nlb_enabled = !var.service_connect_enabled && length(local.nlb_extra_ports) > 0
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
        try(var.service_profiles[code].environment, {}),
        try(local.nlb_environment[service.name], {})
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

check "production_requires_aul_and_att" {
  assert {
    condition     = var.environment != "production" || var.enabled_services == toset(["AUL", "ATT"])
    error_message = "Production promotion scope is restricted to the functional AUL and ATT services until the remaining Module C services are implemented."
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
  nlb_environment = local.nlb_enabled ? {
    "classroom-service" = {
      ATT_GRPC_HOST = aws_lb.modulo_c[0].dns_name
    }
  } : {}
  nlb_service_target_groups = {
    for service_name in distinct([for item in values(local.nlb_extra_ports) : item.service_name]) :
    service_name => [
      for key, item in local.nlb_extra_ports :
      {
        target_group_arn = aws_lb_target_group.extra[key].arn
        container_port   = item.port
      }
      if item.service_name == service_name
    ]
  }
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

resource "aws_security_group" "modulo_c_nlb" {
  count       = local.nlb_enabled ? 1 : 0
  name        = format("%s-modulo-c-nlb", module.tags.name_prefix)
  description = "Internal NLB for Module C service-to-service calls."
  vpc_id      = var.vpc_id
  # No inline egress: the separate egress rules below are authoritative for this group.
  tags = module.tags.tags
}

resource "aws_lb" "modulo_c" {
  count                            = local.nlb_enabled ? 1 : 0
  name_prefix                      = "mp-cnl"
  internal                         = true
  load_balancer_type               = "network"
  security_groups                  = [aws_security_group.modulo_c_nlb[0].id]
  subnets                          = var.private_subnet_ids
  enable_cross_zone_load_balancing = true
  tags                             = module.tags.tags
}

resource "aws_lb_target_group" "extra" {
  for_each             = local.nlb_extra_ports
  name_prefix          = "mp-cxt"
  port                 = each.value.port
  protocol             = "TCP"
  target_type          = "ip"
  vpc_id               = var.vpc_id
  preserve_client_ip   = false
  deregistration_delay = 30
  health_check {
    protocol = "TCP"
  }
  lifecycle {
    create_before_destroy = true
  }
  depends_on = [aws_lb.modulo_c]
  tags       = module.tags.tags
}

resource "aws_lb_listener" "extra" {
  for_each          = local.nlb_extra_ports
  load_balancer_arn = aws_lb.modulo_c[0].arn
  port              = each.value.port
  protocol          = "TCP"
  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.extra[each.key].arn
  }
}

resource "aws_vpc_security_group_ingress_rule" "nlb_from_source" {
  for_each                     = local.nlb_dependency_ports
  security_group_id            = aws_security_group.modulo_c_nlb[0].id
  referenced_security_group_id = module.ecs.task_security_group_ids[each.value.source]
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
  description                  = format("Allow %s to reach the Module C NLB for %s.", each.value.source, each.value.destination)
}

resource "aws_vpc_security_group_egress_rule" "source_to_nlb" {
  for_each                     = local.nlb_dependency_ports
  security_group_id            = module.ecs.task_security_group_ids[each.value.source]
  referenced_security_group_id = aws_security_group.modulo_c_nlb[0].id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
  description                  = format("Allow %s to reach the Module C NLB for %s.", each.value.source, each.value.destination)
}

resource "aws_vpc_security_group_ingress_rule" "nlb_to_destination" {
  for_each                     = local.nlb_dependency_ports
  security_group_id            = module.ecs.task_security_group_ids[each.value.destination]
  referenced_security_group_id = aws_security_group.modulo_c_nlb[0].id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
  description                  = format("Allow the Module C NLB to reach %s for %s.", each.value.destination, each.value.source)
}

resource "aws_vpc_security_group_egress_rule" "nlb_to_destination" {
  for_each                     = local.nlb_dependency_ports
  security_group_id            = aws_security_group.modulo_c_nlb[0].id
  referenced_security_group_id = module.ecs.task_security_group_ids[each.value.destination]
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
  description                  = format("Allow the Module C NLB to reach %s for %s.", each.value.destination, each.value.source)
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
  target_group_arns               = local.target_group_arns
  extra_target_groups             = local.nlb_service_target_groups
  service_dependencies            = var.service_dependencies
  service_connect_enabled         = var.service_connect_enabled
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
