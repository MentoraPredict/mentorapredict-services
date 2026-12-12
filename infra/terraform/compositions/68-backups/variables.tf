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

variable "environment" {
  type    = string
  default = "produccion"
  validation {
    condition     = contains(["staging", "produccion"], var.environment)
    error_message = "Use staging or produccion."
  }
}

variable "database_arns" {
  description = "database_arn of 66-identity-data, 67-keycloak-data and 65-n8n."
  type        = list(string)
}

variable "role_arn" { type = string }

variable "copy_region" {
  description = "Recovery region that receives a copy; null keeps the backups only in this region."
  type        = string
  default     = null
  validation {
    condition     = var.copy_region == null ? true : contains(["us-east-1", "us-west-2"], var.copy_region) && var.copy_region != var.region
    error_message = "The copy goes to the other approved region."
  }
}
