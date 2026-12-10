variable "region" {
  type = string
  validation {
    condition     = contains(["us-east-1", "us-west-2"], var.region)
    error_message = "Use an approved region."
  }
}
variable "owner" { type = string }
variable "cost_center" { type = string }
variable "confidentiality" { type = string }
variable "infrastructure_version" { type = string }
variable "vpc_id" { type = string }
variable "data_subnet_ids" { type = list(string) }
variable "client_security_group_ids" {
  type    = list(string)
  default = []
}
variable "valkey_nodes" {
  description = "One node in QA; production uses a primary and a replica in another zone."
  type        = number
  default     = 1
}
variable "valkey_node_type" {
  type    = string
  default = "cache.t4g.micro"
}
variable "database_engine" {
  description = "rds for QA, aurora for production."
  type        = string
  default     = "rds"
}
variable "database_instance_class" {
  description = "Null is the smallest class of the engine."
  type        = string
  default     = null
}
variable "bastion_security_group_id" {
  description = "Security group of the bastion of 57-connectivity, to administer the data. Null opens nothing."
  type        = string
  default     = null
}

variable "environment" {
  description = "Environment of the resources, which also names them."
  type        = string
  default     = "staging"
  validation {
    condition     = contains(["staging", "produccion"], var.environment)
    error_message = "Use staging or produccion."
  }
}

variable "database_snapshot_identifier" {
  description = "Backup to create the database from, in a recovery."
  type        = string
  default     = null
}
