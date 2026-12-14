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

module "observability" {
  source                      = "../../modules/observability"
  name                        = "${module.tags.name_prefix}-obs"
  region                      = var.region
  vpc_id                      = var.vpc_id
  cluster_arn                 = data.aws_ecs_cluster.platform.arn
  subnet_ids                  = var.application_subnet_ids
  execution_role_arn          = var.execution_role_arn
  grafana_password_secret_arn = var.grafana_password_secret_arn
  bastion_security_group_id   = var.bastion_security_group_id
  source_security_group_ids   = var.source_security_group_ids
  trace_sample_percent        = var.trace_sample_percent
  desired_count               = var.desired_count
}

output "collector_endpoint" {
  value = module.observability.collector_endpoint
}

output "grafana_host" {
  value = module.observability.host
}

output "log_group_name" {
  value = module.observability.log_group_name
}
