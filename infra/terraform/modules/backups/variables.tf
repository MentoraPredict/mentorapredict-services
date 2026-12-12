variable "name" {
  description = "Prefix of the vault of this region and of the plan."
  type        = string
}

variable "database_arns" {
  description = "Databases to back up: Aurora clusters and RDS instances of this region."
  type        = list(string)
  validation {
    condition     = length(var.database_arns) > 0 && alltrue([for arn in var.database_arns : can(regex("^arn:aws[a-z-]*:rds:[a-z0-9-]+:[0-9]{12}:(cluster|db):.+", arn))])
    error_message = "Provide the ARNs of the databases."
  }
}

variable "role_arn" {
  description = "Existing role AWS Backup assumes. In the Learner Lab, LabRole."
  type        = string
  validation {
    condition     = can(regex("^arn:[^:]+:iam::[0-9]{12}:role/.+", var.role_arn))
    error_message = "Provide the ARN of an existing IAM role."
  }
}

variable "copy_vault_name" {
  description = "Vault of the other region that receives a copy of every backup; null keeps them only here."
  type        = string
  default     = null
}

variable "schedule" {
  description = "Twice a day, so that the loss stays under the 24 hours of the objective even if one run fails."
  type        = string
  default     = "cron(0 5,17 * * ? *)"
}

variable "retention_days" {
  type    = number
  default = 14
  validation {
    condition     = var.retention_days >= 7
    error_message = "Keep at least seven days of backups."
  }
}
