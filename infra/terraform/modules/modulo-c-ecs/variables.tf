variable "name_prefix" { type = string }
variable "environment" {
  type = string
  validation {
    condition     = contains(["staging", "production"], var.environment)
    error_message = "environment must be staging or production."
  }
}
variable "region" { type = string }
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
variable "alb_port" {
  description = "Listener port of the shared internal ALB that the tasks reach for the public keys."
  type        = number
  default     = 80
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
variable "extra_target_groups" {
  description = "Additional load balancer target groups keyed by ECS service name, such as the internal NLB for a service's extra ports."
  type = map(list(object({
    target_group_arn = string
    container_port   = number
  })))
  default = {}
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
variable "task_role_arns" {
  description = "Per-service ECS task role ARNs created by 80-modulo-c. This module never creates a task role."
  type        = map(string)
  validation {
    condition     = length(setsubtract(toset(keys(var.services)), toset(keys(var.task_role_arns)))) == 0
    error_message = "Every enabled service requires its task role ARN from 80-modulo-c."
  }
}
variable "ssm_prefix" { type = string }
variable "services" {
  description = "Enabled Module C services and their Fargate, scaling, network and runtime settings."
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
    valkey_enabled                    = bool
    kafka_enabled                     = bool
    s3_enabled                        = bool
    environment                       = map(string)
    secrets                           = map(string)
    health_check_grace_period_seconds = number
    extra_ports = optional(list(object({
      name         = string
      port         = number
      app_protocol = optional(string, "tcp")
    })), [])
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
      service.target_cpu > 0 && service.target_cpu <= 100 &&
      service.target_memory > 0 && service.target_memory <= 100 &&
      alltrue([for extra in service.extra_ports : extra.port >= 1 && extra.port <= 65535])
    ])
    error_message = "Ports, replica ranges and scaling percentages must be valid."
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

variable "service_connect_enabled" {
  description = "Create the Cloud Map namespace and register the services in ECS Service Connect. Off by default: the AWS Academy Learner Lab denies servicediscovery:CreateHttpNamespace, so QA attaches an internal NLB through extra_target_groups instead."
  type        = bool
  default     = false
}
