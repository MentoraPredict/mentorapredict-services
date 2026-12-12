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
variable "application_subnet_ids" { type = list(string) }
variable "cluster_name" { type = string }
variable "execution_role_arn" { type = string }

variable "instance_profile_name" {
  type    = string
  default = "LabInstanceProfile"
}

variable "client_security_group_ids" {
  description = "Security groups of the services allowed to connect, from the 60-platform outputs."
  type        = map(string)
  default     = {}
}

variable "kafka" {
  description = "Overrides of Kafka; see modules/brokers."
  type = object({
    nodes            = optional(number)
    image            = optional(string)
    instance_type    = optional(string)
    memory           = optional(number)
    data_volume_size = optional(number)
  })
  default = {}
}

variable "rabbitmq" {
  description = "Overrides of RabbitMQ; see modules/brokers. Secrets are ARNs, never values."
  type = object({
    nodes               = optional(number)
    cookie_secret_arn   = optional(string)
    image               = optional(string)
    instance_type       = optional(string)
    memory              = optional(number)
    data_volume_size    = optional(number)
    user_secret_arn     = optional(string)
    password_secret_arn = optional(string)
  })
  default = {}
}

variable "eureka" {
  description = "Eureka image from ECR; null leaves Eureka out."
  type = object({
    image  = string
    cpu    = optional(number)
    memory = optional(number)
  })
  default = null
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
