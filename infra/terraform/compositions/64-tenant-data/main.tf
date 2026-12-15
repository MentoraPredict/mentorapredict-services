module "tags" {
  source                 = "../../modules/tags"
  environment            = var.environment
  region                 = var.region
  owner                  = var.owner
  cost_center            = var.cost_center
  layer                  = "datos"
  module                 = "a"
  service                = "TEN"
  confidentiality        = var.confidentiality
  infrastructure_version = var.infrastructure_version
}

provider "aws" {
  region = var.region
  default_tags {
    tags = module.tags.tags
  }
}

# tenant-service keeps the institution and its history, apart from the data of the others.
module "database" {
  source          = "../../modules/postgres-database"
  name_prefix     = module.tags.name_prefix
  name_suffix     = "ten-db"
  database_name   = "ten"
  admin_username  = "tenant_admin"
  vpc_id          = var.vpc_id
  data_subnet_ids = var.data_subnet_ids
  instance_class  = var.database_instance_class
  engine          = var.database_engine

  snapshot_identifier = var.database_snapshot_identifier
}

# The bastion reaches it to create the roles tenant-service uses.
resource "aws_vpc_security_group_egress_rule" "bastion" {
  count                        = var.bastion_security_group_id == null ? 0 : 1
  security_group_id            = var.bastion_security_group_id
  referenced_security_group_id = module.database.security_group_id
  ip_protocol                  = "tcp"
  from_port                    = 5432
  to_port                      = 5432
}

resource "aws_vpc_security_group_ingress_rule" "bastion" {
  count                        = var.bastion_security_group_id == null ? 0 : 1
  security_group_id            = module.database.security_group_id
  referenced_security_group_id = var.bastion_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = 5432
  to_port                      = 5432
}
