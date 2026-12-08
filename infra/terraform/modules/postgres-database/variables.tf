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

variable "instance_class" {
  type    = string
  default = "db.t4g.micro"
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

variable "backup_retention_days" {
  type    = number
  default = 1
}
