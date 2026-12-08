module "tags" {
  source                 = "../../modules/tags"
  environment            = "staging"
  region                 = var.region
  owner                  = var.owner
  cost_center            = var.cost_center
  layer                  = "datos"
  module                 = "a"
  service                = "IDN"
  confidentiality        = var.confidentiality
  infrastructure_version = var.infrastructure_version
}

provider "aws" {
  region = var.region
  default_tags {
    tags = module.tags.tags
  }
}

module "valkey" {
  source                    = "../../modules/identity-valkey"
  name_prefix               = module.tags.name_prefix
  vpc_id                    = var.vpc_id
  data_subnet_ids           = var.data_subnet_ids
  client_security_group_ids = var.client_security_group_ids
  node_type                 = var.valkey_node_type
}
