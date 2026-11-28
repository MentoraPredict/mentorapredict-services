module "tags" {
  source                 = "../../modules/tags"
  environment            = "staging"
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

module "ecs" {
  source             = "../../modules/ecs"
  name               = "${module.tags.name_prefix}-ecs"
  region             = var.region
  vpc_id             = var.vpc_id
  subnet_ids         = var.subnet_ids
  execution_role_arn = var.execution_role_arn
  services           = var.services
}
