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

# 60-platform publishes the cluster name; the service needs its ARN.
data "aws_ecs_cluster" "platform" {
  cluster_name = var.cluster_name
}

module "n8n" {
  source                    = "../../modules/n8n"
  name                      = "${module.tags.name_prefix}-n8n"
  region                    = var.region
  vpc_id                    = var.vpc_id
  cluster_arn               = data.aws_ecs_cluster.platform.arn
  application_subnet_ids    = var.application_subnet_ids
  data_subnet_ids           = var.data_subnet_ids
  execution_role_arn        = var.execution_role_arn
  image                     = var.image
  secret_arns               = var.secret_arns
  db_password_version       = var.db_password_version
  db_ca_certificate         = file(var.db_ca_certificate_file)
  bastion_security_group_id = var.bastion_security_group_id
  broker_security_group_id  = var.broker_security_group_id
  desired_count             = var.desired_count
  db_snapshot_identifier    = var.db_snapshot_identifier
}

output "service_name" {
  value = module.n8n.service_name
}

output "database_arn" {
  value = module.n8n.database_arn
}

output "database_address" {
  value = module.n8n.database_address
}

output "log_group_name" {
  value = module.n8n.log_group_name
}
