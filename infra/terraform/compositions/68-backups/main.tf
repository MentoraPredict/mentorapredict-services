module "tags" {
  source                 = "../../modules/tags"
  environment            = var.environment
  region                 = var.region
  owner                  = var.owner
  cost_center            = var.cost_center
  layer                  = "datos"
  module                 = "a"
  confidentiality        = var.confidentiality
  infrastructure_version = var.infrastructure_version
}

# The same tags for the other region, which also names its vault.
module "copy_tags" {
  source                 = "../../modules/tags"
  environment            = var.environment
  region                 = coalesce(var.copy_region, var.region)
  owner                  = var.owner
  cost_center            = var.cost_center
  layer                  = "datos"
  module                 = "a"
  confidentiality        = var.confidentiality
  infrastructure_version = var.infrastructure_version
}

provider "aws" {
  region = var.region
  default_tags {
    tags = module.tags.tags
  }
}

provider "aws" {
  alias  = "copy"
  region = coalesce(var.copy_region, var.region)
  default_tags {
    tags = module.copy_tags.tags
  }
}

module "backups" {
  source = "../../modules/backups"
  providers = {
    aws      = aws
    aws.copy = aws.copy
  }
  name            = "${module.tags.name_prefix}-backups"
  database_arns   = var.database_arns
  role_arn        = var.role_arn
  copy_vault_name = var.copy_region == null ? null : "${module.copy_tags.name_prefix}-recovery"
}
