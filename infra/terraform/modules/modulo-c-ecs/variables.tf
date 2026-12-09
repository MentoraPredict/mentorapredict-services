variable "name_prefix" { type = string }
variable "environment" {
  type = string
  validation {
    condition     = contains(["staging", "production"], var.environment)
    error_message = "environment must be staging or production."
  }
}
variable "region" { type = string }
variable "account_id" {
  type = string
  validation {
    condition     = can(regex("^[0-9]{12}$", var.account_id))
    error_message = "account_id must be a 12-digit AWS account ID."
  }
}
variable "cluster_name" {
  description = "Name of the shared ECS cluster. This module never creates a cluster."
  type        = string
}
variable "cluster_arn" {
  description = "ARN of the shared ECS cluster created by the platform owner."
  type        = string
}
variable "execution_role_arn" {
  description = "Shared execution role; it must pull images, write logs, and retrieve C runtime and migration secrets using their KMS keys."
  type        = string
}
variable "vpc_id" { type = string }
variable "vpc_cidr_block" {
  description = "Primary CIDR block of the shared VPC, used only for VPC resolver DNS egress."
  type        = string
}
variable "private_subnet_ids" {
  type = list(string)
  validation {
    condition     = length(var.private_subnet_ids) >= 2
    error_message = "ECS tasks require at least two private subnets."
  }
}
variable "database_security_group_id" { type = string }
variable "database_port" {
  type    = number
  default = 5432
}
variable "cache_security_group_id" { type = string }
variable "cache_port" {
  type    = number
  default = 6379
}
variable "kafka_security_group_id" {
  type     = string
  default  = null
  nullable = true
}
variable "kafka_port" {
  type    = number
  default = 9098
}
variable "s3_prefix_list_id" {
  type     = string
  default  = null
  nullable = true
}
variable "vpc_endpoint_security_group_ids" {
  type    = list(string)
  default = []
}
variable "alb_security_group_id" {
  type     = string
  default  = null
  nullable = true
}
variable "target_group_arns" {
  description = "Existing ALB target groups keyed by ECS service name; no target groups or listeners are created."
  type        = map(string)
  default     = {}
}
variable "service_dependencies" {
  description = "Explicit internal calls keyed by source ECS service name, with destination service names as values."
  type        = map(list(string))
  default     = {}
}
variable "log_retention_days" {
  type    = number
  default = 30
}
variable "log_kms_key_arn" {
  type     = string
  default  = null
  nullable = true
}
variable "alarm_topic_arn" {
  type     = string
  default  = null
  nullable = true
}
variable "role_name_prefix" { type = string }
variable "ssm_prefix" { type = string }
variable "services" {
  description = "Enabled Module C services and their Fargate, scaling, data and IAM settings."
  type = map(object({
    service_code                      = string
    level                             = number
    image                             = string
    port                              = number
    cpu                               = number
    memory                            = number
    desired_count                     = number
    min_count                         = number
    max_count                         = number
    target_cpu                        = number
    target_memory                     = number
    db_pool_max                       = number
    db_secret_arn                     = string
    db_owner_secret_arn               = string
    db_kms_key_arn                    = string
    data_kms_key_arn                  = string
    valkey_enabled                    = bool
    valkey_secret_arn                 = string
    kafka_enabled                     = bool
    kafka_cluster_arn                 = string
    kafka_topics                      = list(string)
    kafka_additional_read_topics      = list(string)
    kafka_consumer_group_prefix       = string
    s3_enabled                        = bool
    s3_bucket_arns                    = list(string)
    s3_kms_key_arns                   = list(string)
    additional_policy_json            = optional(string)
    environment                       = map(string)
    secrets                           = map(string)
    health_check_grace_period_seconds = number
  }))
  validation {
    condition = alltrue([
      for service in values(var.services) :
      service.level == 1 || service.level == 2
    ])
    error_message = "Every service must use a catalogue criticality level of 1 or 2."
  }
  validation {
    condition = alltrue([
      for service in values(var.services) :
      service.port >= 1 && service.port <= 65535 &&
      service.min_count >= 1 &&
      service.desired_count >= service.min_count &&
      service.desired_count <= service.max_count &&
      service.max_count >= service.min_count &&
      service.db_pool_max >= 1 &&
      service.target_cpu > 0 && service.target_cpu <= 100 &&
      service.target_memory > 0 && service.target_memory <= 100
    ])
    error_message = "Ports, replica ranges, DB pool limits and scaling percentages must be valid."
  }
  validation {
    condition = alltrue([
      for service in values(var.services) :
      can(regex(":[^/]+$", service.image)) && !endswith(lower(service.image), ":latest")
    ])
    error_message = "Use an explicitly versioned image tag or digest; the latest tag is prohibited."
  }
}
variable "tags" { type = map(string) }
