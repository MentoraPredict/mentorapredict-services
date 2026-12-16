variable "name" {
  description = "Prefix of the resource names."
  type        = string
}

variable "region" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "cluster_arn" {
  description = "Existing ECS cluster, from 60-platform."
  type        = string
}

variable "application_subnet_ids" {
  description = "Private application subnets. Their route table must reach the internet through NAT."
  type        = list(string)
  validation {
    condition     = length(var.application_subnet_ids) >= 2
    error_message = "Provide at least two private application subnets."
  }
}

variable "data_subnet_ids" {
  description = "Private data subnets for PostgreSQL, in at least two zones."
  type        = list(string)
  validation {
    condition     = length(var.data_subnet_ids) >= 2
    error_message = "Provide at least two private data subnets."
  }
}

variable "execution_role_arn" {
  description = "Existing task execution role. It must pull the image, write logs and read both secrets."
  type        = string
  validation {
    condition     = can(regex("^arn:[^:]+:iam::[0-9]{12}:role/.+", var.execution_role_arn))
    error_message = "Provide the ARN of an existing IAM role."
  }
}

variable "image" {
  description = "n8n image pinned by digest. Keep the version in line with compose.yml."
  type        = string
  validation {
    condition     = can(regex("@sha256:[a-f0-9]{64}$", var.image))
    error_message = "Pin the image by digest."
  }
}

variable "secret_arns" {
  description = "Existing Secrets Manager secrets, each one a plain text value. Terraform never creates their values."
  type = object({
    encryption_key = string
    db_password    = string
  })
  validation {
    condition = alltrue([
      for arn in values(var.secret_arns) : can(regex("^arn:[^:]+:secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:.+", arn))
    ])
    error_message = "Every value must be the full ARN of a secret."
  }
}

variable "db_password_version" {
  description = "Increase it after changing the database password secret, so RDS receives the new value."
  type        = number
  default     = 1
}

variable "db_ca_certificate" {
  description = "PEM bundle of the RDS certificate authority of the region. It is public, not a secret."
  type        = string
  validation {
    condition     = startswith(trimspace(var.db_ca_certificate), "-----BEGIN CERTIFICATE-----")
    error_message = "Provide the RDS CA bundle in PEM format."
  }
}

variable "db_instance_class" {
  type    = string
  default = "db.t4g.micro"
}

variable "db_backup_retention_days" {
  type    = number
  default = 1
}

variable "db_deletion_protection" {
  type    = bool
  default = true
}

variable "desired_count" {
  description = "0 keeps n8n stopped. It never runs more than one task."
  type        = number
  default     = 1
  validation {
    condition     = contains([0, 1], var.desired_count)
    error_message = "n8n runs as a single instance: use 0 or 1."
  }
}

variable "cpu" {
  type    = number
  default = 512
}

variable "memory" {
  type    = number
  default = 1024
}

variable "bastion_security_group_id" {
  description = "Security group of the SSM bastion, the only way to reach the n8n editor."
  type        = string
}

variable "broker_security_group_id" {
  description = "Security group of the internal load balancer of the brokers, to reach RabbitMQ. Null while there are no brokers."
  type        = string
  default     = null
}

variable "log_retention_days" {
  type    = number
  default = 30
}

variable "db_snapshot_identifier" {
  description = "Backup to create the database from, in a recovery; null creates it empty."
  type        = string
  default     = null
}
