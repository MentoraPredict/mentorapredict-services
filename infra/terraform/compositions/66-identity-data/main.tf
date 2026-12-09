module "tags" {
  source                 = "../../modules/tags"
  environment            = var.environment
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
  num_cache_clusters        = var.valkey_nodes
}

module "database" {
  source      = "../../modules/postgres-database"
  name_prefix = module.tags.name_prefix
  name_suffix = "idn-db"
  # RDS reserves the word "identity".
  database_name   = "idn"
  admin_username  = "identity_admin"
  vpc_id          = var.vpc_id
  data_subnet_ids = var.data_subnet_ids
  instance_class  = var.database_instance_class
  engine          = var.database_engine

  snapshot_identifier = var.database_snapshot_identifier
}

# The bastion reaches the database to create its roles, and Valkey to load the state of the
# institution. The services get their own access where they are deployed.
locals {
  administration = var.bastion_security_group_id == null ? {} : {
    database = { security_group_id = module.database.security_group_id, port = 5432 }
    valkey   = { security_group_id = module.valkey.security_group_id, port = 6379 }
  }
}

resource "aws_vpc_security_group_egress_rule" "bastion" {
  for_each                     = local.administration
  security_group_id            = var.bastion_security_group_id
  referenced_security_group_id = each.value.security_group_id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}

resource "aws_vpc_security_group_ingress_rule" "bastion" {
  for_each                     = local.administration
  security_group_id            = each.value.security_group_id
  referenced_security_group_id = var.bastion_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}
