variable "region" {
  description = "AWS region of the selected institutional installation."
  type        = string
  default     = "us-east-1"
  validation {
    condition     = can(regex("^[a-z]{2}(-gov)?-[a-z]+-[0-9]+$", var.region))
    error_message = "region must be a valid AWS region identifier."
  }
}

variable "account_id" {
  description = "AWS account that owns the Module C resources."
  type        = string
  validation {
    condition     = can(regex("^[0-9]{12}$", var.account_id))
    error_message = "account_id must be a 12-digit AWS account ID."
  }
}

variable "environment" {
  description = "Environment of the resources. QA and production use separate state keys."
  type        = string
  default     = "staging"
  validation {
    condition     = contains(["staging", "production"], var.environment)
    error_message = "environment must be staging or production."
  }
}

variable "owner" { type = string }
variable "cost_center" { type = string }
variable "layer" {
  type    = string
  default = "app-modulo-c"
}
variable "module" {
  type    = string
  default = "c"
  validation {
    condition     = var.module == "c"
    error_message = "This composition only creates Module C resources."
  }
}
variable "confidentiality" {
  type    = string
  default = "datos-personales"
  validation {
    condition     = contains(["datos-personales", "interno", "publico"], var.confidentiality)
    error_message = "confidentiality must be datos-personales, interno or publico."
  }
}
variable "infrastructure_version" { type = string }
variable "vpc_id" { type = string }
variable "data_subnet_ids" {
  type = list(string)
  validation {
    condition     = var.environment == "production" ? length(var.data_subnet_ids) >= 3 : length(var.data_subnet_ids) >= 2
    error_message = "QA requires at least two data subnets; production requires at least three."
  }
}
variable "postgres_client_security_group_ids" {
  description = "Existing Module A Fargate task security groups for the ten Module C services, allowed to reach PostgreSQL."
  type        = list(string)
  default     = []
}
variable "valkey_client_security_group_ids" {
  description = "Only AUL and CNT task security groups, allowed to reach the Valkey cache."
  type        = list(string)
  default     = []
}
variable "bastion_security_group_id" {
  description = "Bastion security group allowed to tunnel the administrative connections of layers 81 and 82."
  type        = string
  default     = null
  nullable    = true
}
variable "kafka_bootstrap_brokers" {
  type    = string
  default = ""
}
variable "kafka_cluster_arn" {
  description = "Approved MSK cluster ARN used to scope Kafka IAM grants. Empty in QA, where the shared broker is plaintext."
  type        = string
  default     = ""
}
variable "additional_kafka_read_topics" {
  description = "Upstream Module A/B topics consumed by C beyond the canonical contract, keyed by service code."
  type        = map(list(string))
  default     = {}
}
variable "service_overrides" {
  description = "Documented per-service exceptions: exact consumer-group prefix, extra S3 buckets/keys and additional policy JSON."
  type = map(object({
    kafka_consumer_group_prefix = optional(string, "")
    s3_bucket_arns              = optional(list(string), [])
    s3_kms_key_arns             = optional(list(string), [])
    additional_policy_json      = optional(string)
  }))
  default = {}
  validation {
    condition = length(setsubtract(toset(keys(var.service_overrides)), toset([
      "AUL", "CNT", "ASG", "CUE", "GRD", "ATT", "ATC", "ANL", "RPT", "RSK"
    ]))) == 0
    error_message = "service_overrides contains an unknown Module C service code."
  }
}
variable "create_service_roles" {
  description = "Create one ECS task role and least-privilege policy per service. Set false only when the lab forces reuse of an existing role."
  type        = bool
  default     = true
}
variable "existing_service_role_arn" {
  type     = string
  default  = null
  nullable = true
}
variable "content_bucket_arns" {
  type    = list(string)
  default = []
}
variable "content_kms_key_arns" {
  type    = list(string)
  default = []
}
variable "rotation_lambda_arn" {
  type     = string
  default  = null
  nullable = true
}
variable "role_name_prefix" {
  type    = string
  default = "mentora-qa"
}
variable "ssm_prefix" {
  type    = string
  default = "/mentora/staging/modulo-c"
}
variable "kms_deletion_window_in_days" {
  type    = number
  default = 30
}
variable "rds_instance_class" {
  type    = string
  default = "db.t4g.medium"
}
variable "rds_allocated_storage" {
  type    = number
  default = 100
}
variable "rds_max_allocated_storage" {
  type    = number
  default = 200
}
variable "rds_backup_retention_period" {
  type    = number
  default = 7
}
variable "rds_multi_az" {
  type    = bool
  default = false
}
variable "rds_deletion_protection" {
  type    = bool
  default = false
}
variable "rds_skip_final_snapshot" {
  type    = bool
  default = true
}
variable "rds_master_username" {
  type    = string
  default = "mentora_admin"
}
variable "rds_ca_cert_identifier" {
  type    = string
  default = "rds-ca-rsa2048-g1"
}
variable "valkey_node_type" {
  type    = string
  default = "cache.t4g.micro"
}
variable "valkey_num_cache_clusters" {
  type    = number
  default = 1
}
variable "valkey_engine_version" {
  type    = string
  default = "7.2"
}
variable "valkey_snapshot_retention_limit" {
  type    = number
  default = 0
}
