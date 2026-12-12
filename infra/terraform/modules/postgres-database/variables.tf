variable "name_prefix" {
  description = "Resource name prefix produced by the shared tags module."
  type        = string
}

variable "name_suffix" {
  description = "Tells apart the databases of one environment, as in idn-db."
  type        = string
}

variable "database_name" {
  type = string
}

variable "admin_username" {
  description = "Master user of RDS. Applications use their own roles, never this one."
  type        = string
}

variable "vpc_id" {
  type = string
}

variable "data_subnet_ids" {
  description = "Data subnets of the network composition, in different availability zones."
  type        = list(string)
  validation {
    condition     = length(var.data_subnet_ids) >= 2
    error_message = "Provide at least two data subnets in different availability zones."
  }
}

variable "engine" {
  description = "rds for a QA, aurora for production."
  type        = string
  default     = "rds"
  validation {
    condition     = contains(["rds", "aurora"], var.engine)
    error_message = "Use rds or aurora."
  }
}

variable "instance_class" {
  description = "Null is the smallest class of each engine."
  type        = string
  default     = null
}

variable "aurora_engine_version" {
  description = "Check the versions of the region with aws rds describe-db-engine-versions."
  type        = string
  default     = "17.4"
}

variable "aurora_instances" {
  description = "A writer and its readers, spread over the zones."
  type        = number
  default     = 2
  validation {
    condition     = var.aurora_instances >= 2
    error_message = "Production needs at least a writer and a reader."
  }
}

variable "engine_version" {
  description = "Major version of PostgreSQL, the same as the local environment."
  type        = string
  default     = "17"
}

variable "allocated_storage" {
  description = "Gibibytes."
  type        = number
  default     = 20
}

variable "snapshot_identifier" {
  description = "Backup to create the database from, as in a recovery; null creates it empty. It only matters when the database is created."
  type        = string
  default     = null
}

variable "backup_retention_days" {
  type    = number
  default = 1
}
