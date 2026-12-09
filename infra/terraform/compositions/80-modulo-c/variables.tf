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
variable "client_security_group_ids" {
  description = "Legacy QA workload security groups. ECS ingress is attached by composition 83."
  type        = list(string)
  default     = []
}
variable "oidc_provider_arn" {
  description = "Legacy QA EKS OIDC provider ARN. Production ECS roles are created by composition 83."
  type        = string
  default     = ""
}
variable "oidc_issuer" {
  description = "Legacy QA EKS OIDC issuer without https://."
  type        = string
  default     = ""
}
variable "kafka_bootstrap_brokers" {
  type    = string
  default = ""
}
variable "create_service_roles" {
  description = "Create legacy QA IRSA roles. Set false for production; composition 83 creates ECS task roles."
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
variable "namespace" {
  description = "Legacy Kubernetes namespace retained for QA IRSA."
  type        = string
  default     = "modulo-c"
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
