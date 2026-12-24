variable "region" {
  type    = string
  default = "us-east-1"
}
variable "environment" {
  type = string
  validation {
    condition     = contains(["staging", "production"], var.environment)
    error_message = "environment must be staging or production."
  }
}
variable "owner" { type = string }
variable "cost_center" { type = string }
variable "infrastructure_version" { type = string }
variable "cluster_name" { type = string }
variable "execution_role_arn" { type = string }
variable "vpc_id" { type = string }
variable "vpc_cidr_block" { type = string }
variable "private_subnet_ids" {
  type = list(string)
  validation {
    condition     = var.environment == "production" ? length(var.private_subnet_ids) >= 3 : length(var.private_subnet_ids) >= 2
    error_message = "QA requires at least two private subnets; production requires at least three."
  }
}
variable "data_state_bucket" { type = string }
variable "data_state_key" { type = string }
variable "data_state_region" {
  type    = string
  default = "us-east-1"
}
variable "enabled_services" {
  type = set(string)
  validation {
    condition = length(setsubtract(var.enabled_services, toset([
      "AUL", "CNT", "ASG", "CUE", "GRD", "ATT", "ATC", "ANL", "RPT", "RSK"
    ]))) == 0
    error_message = "enabled_services contains an unknown Module C service code."
  }
}
variable "image_uris" { type = map(string) }
variable "service_profiles" {
  type = map(object({
    port                              = number
    cpu                               = number
    memory                            = number
    desired_count                     = number
    min_count                         = number
    max_count                         = number
    target_cpu                        = number
    target_memory                     = number
    db_pool_max                       = number
    environment                       = optional(map(string), {})
    secrets                           = optional(map(string), {})
    health_check_grace_period_seconds = optional(number, 60)
    extra_ports = optional(list(object({
      name         = string
      port         = number
      app_protocol = optional(string, "tcp")
    })), [])
  }))
}
variable "common_environment" {
  description = "Environment variables shared by Module C services, such as Module A JWT issuer/JWKS endpoints."
  type        = map(string)
  default     = {}
}
variable "additional_kafka_read_topics" {
  description = "Upstream Module A/B topic names consumed by C services, keyed by service code. These are granted read-only access."
  type        = map(list(string))
  default     = {}
}
variable "database_max_connections" { type = number }
variable "kafka_bootstrap_brokers" {
  type    = string
  default = ""
}
variable "kafka_cluster_arn" {
  type    = string
  default = ""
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
variable "alb_listener_arn" {
  description = "Listener of the shared internal ALB. Null leaves the services without a public route."
  type        = string
  default     = null
  nullable    = true
}
variable "alb_port" {
  description = "Listener port of the shared internal ALB that the tasks use for the public keys."
  type        = number
  default     = 80
}
variable "target_group_arns" {
  type    = map(string)
  default = {}
}
variable "service_dependencies" {
  type    = map(list(string))
  default = {}
}
variable "eureka_security_group_id" {
  description = "Security group of the internal NLB that fronts Eureka; null leaves the registry rules out."
  type        = string
  default     = null
  nullable    = true
}
variable "eureka_port" {
  description = "TCP port of Eureka on the brokers NLB."
  type        = number
  default     = 8761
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
variable "ssm_prefix" { type = string }
variable "authorization_valkey_secret_arn" {
  description = "Secret of 66-identity-data with the url of the Valkey of the authorization state. The shared execution role must be able to read it."
  type        = string
  validation {
    condition     = can(regex("^arn:aws[a-z-]*:secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:.+$", var.authorization_valkey_secret_arn))
    error_message = "Supply the ARN of the Valkey secret of identity-service."
  }
}
variable "authorization_valkey_security_group_id" {
  description = "Security group of that Valkey (66-identity-data)."
  type        = string
}
