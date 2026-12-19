module "tags" {
  source                 = "../../modules/tags"
  environment            = var.environment
  region                 = var.region
  owner                  = var.owner
  cost_center            = var.cost_center
  layer                  = "plataforma"
  module                 = "plataforma"
  confidentiality        = var.confidentiality
  infrastructure_version = var.infrastructure_version
}

provider "aws" {
  region = var.region
  default_tags {
    tags = module.tags.tags
  }
}

module "alb" {
  count  = var.alb == null ? 0 : 1
  source = "../../modules/alb"

  name                           = module.tags.name_prefix
  vpc_id                         = var.vpc_id
  subnet_ids                     = var.subnet_ids
  listener_port                  = var.alb.listener_port
  certificate_arn                = var.alb.certificate_arn
  allowed_source_security_groups = var.alb.allowed_source_security_groups
  services = {
    for name, route in var.alb.routes : name => {
      port              = var.services[name].port
      path_patterns     = route.path_patterns
      priority          = route.priority
      health_check_path = route.health_check_path
    } if contains(keys(var.services), name)
  }
}

module "ecs" {
  source              = "../../modules/ecs"
  name                = "${module.tags.name_prefix}-ecs"
  service_name_prefix = "${module.tags.name_prefix}-"
  region              = var.region
  vpc_id              = var.vpc_id
  subnet_ids          = var.subnet_ids
  execution_role_arn  = var.execution_role_arn
  services            = var.services
  target_group_arns   = var.alb == null ? {} : module.alb[0].target_group_arns
  service_connections = var.service_connections
}

resource "aws_vpc_security_group_ingress_rule" "alb_to_tasks" {
  for_each                     = var.alb == null ? {} : { for name, route in var.alb.routes : name => route if contains(keys(var.services), name) }
  security_group_id            = module.ecs.task_security_group_ids[each.key]
  referenced_security_group_id = module.alb[0].security_group_id
  ip_protocol                  = "tcp"
  from_port                    = var.services[each.key].port
  to_port                      = var.services[each.key].port
}

resource "aws_vpc_security_group_egress_rule" "alb_to_tasks" {
  for_each                     = var.alb == null ? {} : { for name, route in var.alb.routes : name => route if contains(keys(var.services), name) }
  security_group_id            = module.alb[0].security_group_id
  referenced_security_group_id = module.ecs.task_security_group_ids[each.key]
  ip_protocol                  = "tcp"
  from_port                    = var.services[each.key].port
  to_port                      = var.services[each.key].port
}

resource "aws_vpc_security_group_egress_rule" "data" {
  for_each                     = var.data_connections
  security_group_id            = module.ecs.task_security_group_ids[each.value.service]
  referenced_security_group_id = each.value.security_group_id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}

resource "aws_vpc_security_group_ingress_rule" "data" {
  for_each                     = var.data_connections
  security_group_id            = each.value.security_group_id
  referenced_security_group_id = module.ecs.task_security_group_ids[each.value.service]
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}

# Who reaches the ALB from inside, besides the VPC link that 70-edge opens.
locals {
  alb_clients = var.alb == null ? {} : merge(
    { for name in var.alb_callers : name => module.ecs.task_security_group_ids[name] },
    var.bastion_security_group_id == null ? {} : { bastion = var.bastion_security_group_id }
  )
}

resource "aws_vpc_security_group_egress_rule" "to_alb" {
  for_each                     = local.alb_clients
  security_group_id            = each.value
  referenced_security_group_id = module.alb[0].security_group_id
  ip_protocol                  = "tcp"
  from_port                    = var.alb.listener_port
  to_port                      = var.alb.listener_port
}

resource "aws_vpc_security_group_ingress_rule" "from_clients" {
  for_each                     = local.alb_clients
  security_group_id            = module.alb[0].security_group_id
  referenced_security_group_id = each.value
  ip_protocol                  = "tcp"
  from_port                    = var.alb.listener_port
  to_port                      = var.alb.listener_port
}
