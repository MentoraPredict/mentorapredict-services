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

module "authorizer" {
  source                   = "../../modules/api-authorizer"
  name                     = "${module.tags.name_prefix}-authorizer"
  vpc_id                   = var.vpc_id
  subnet_ids               = var.subnet_ids
  package_path             = var.authorizer_package_path
  role_arn                 = var.authorizer_role_arn
  secret_arn               = var.authorizer_secret_arn
  valkey_security_group_id = var.valkey_security_group_id
  alb_security_group_id    = var.alb_security_group_id
  alb_port                 = var.backend_port
  # An authorizer only accepts key sets over HTTPS, and the internal ALB has no certificate without
  # a domain: it reads the public one that this gateway publishes.
  trusted_issuers = merge({
    (var.identity_issuer) = {
      jwks_uri             = "${var.public_base_url == null ? module.gateway.public_url : var.public_base_url}/oauth2/jwks"
      audience             = "mentora-api"
      max_lifetime_seconds = 300
    }
  }, var.additional_trusted_issuers)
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
  authorizer_lambda_arn   = module.authorizer.function_arn
  enable_default_endpoint = var.enable_default_endpoint
  allowed_origin          = var.allowed_origin
  usage_plans             = var.usage_plans
  api_key_plan_bindings   = var.api_key_plan_bindings
  stage_name              = var.stage_name
  public_routes           = var.public_routes
  web_path                = var.web_path
  web_origin              = var.web_origin
  keycloak_realm          = var.keycloak_realm
}
