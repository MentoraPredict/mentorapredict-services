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
variable "cluster_name" {
  description = "ECS cluster, from the cluster_name output of 60-platform."
  type        = string
}
variable "application_subnet_ids" { type = list(string) }
variable "data_subnet_ids" { type = list(string) }
variable "execution_role_arn" { type = string }
variable "image" { type = string }
variable "secret_arns" {
  type = object({
    encryption_key = string
    db_password    = string
  })
}
variable "db_password_version" {
  type    = number
  default = 1
}
variable "db_ca_certificate_file" {
  description = "Local path of the RDS CA bundle of the region, in PEM format."
  type        = string
}
variable "bastion_security_group_id" { type = string }
variable "broker_security_group_id" {
  type    = string
  default = null
}
variable "desired_count" {
  type    = number
  default = 1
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

variable "db_snapshot_identifier" {
  description = "Backup to create the database from, in a recovery."
  type        = string
  default     = null
}
