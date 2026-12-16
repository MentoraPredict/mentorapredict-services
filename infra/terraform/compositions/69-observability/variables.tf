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
variable "execution_role_arn" { type = string }
variable "grafana_password_secret_arn" { type = string }
variable "bastion_security_group_id" { type = string }
variable "source_security_group_ids" {
  description = "Services that send telemetry, from the task_security_group_ids output of 60-platform."
  type        = map(string)
}
variable "trace_sample_percent" {
  type    = number
  default = 5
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
