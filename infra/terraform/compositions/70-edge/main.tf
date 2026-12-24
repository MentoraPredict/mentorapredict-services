module "tags" {
  source                 = "../../modules/tags"
  environment            = var.environment
  region                 = var.region
  owner                  = var.owner
  cost_center            = var.cost_center
  layer                  = "borde"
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

module "gateway" {
  source                  = "../../modules/api-gateway"
  name                    = "${module.tags.name_prefix}-api"
  region                  = var.region
  vpc_id                  = var.vpc_id
  subnet_ids              = var.subnet_ids
  alb_arn                 = var.alb_arn
  alb_security_group_id   = var.alb_security_group_id
  backend_uri             = var.backend_uri
  backend_port            = var.backend_port
  enable_default_endpoint = var.enable_default_endpoint
  allowed_origin          = var.allowed_origin
  throttle                = var.throttle
  stage_name              = var.stage_name
  public_routes           = var.public_routes
  web_path                = var.web_path
  web_origin              = var.web_origin
  keycloak_realm          = var.keycloak_realm
}
