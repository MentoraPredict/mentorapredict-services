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

# 60-platform publishes the cluster name; the services need its ARN.
data "aws_ecs_cluster" "platform" {
  cluster_name = var.cluster_name
}

module "brokers" {
  source                    = "../../modules/brokers"
  name                      = "${module.tags.name_prefix}-brokers"
  region                    = var.region
  vpc_id                    = var.vpc_id
  subnet_ids                = var.application_subnet_ids
  cluster_arn               = data.aws_ecs_cluster.platform.arn
  execution_role_arn        = var.execution_role_arn
  instance_profile_name     = var.instance_profile_name
  client_security_group_ids = var.client_security_group_ids
  kafka                     = var.kafka
  rabbitmq                  = var.rabbitmq
  eureka                    = var.eureka
}
