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
variable "subnet_ids" { type = list(string) }
variable "execution_role_arn" { type = string }
variable "service_connections" {
  description = "Explicitly permitted TCP calls between ECS services."
  type = map(object({
    source      = string
    destination = string
    port        = number
  }))
  default = {}
}
variable "services" {
  type = map(object({
    image         = string
    port          = number
    protocol      = optional(string, "http")
    cpu           = optional(number, 256)
    memory        = optional(number, 512)
    desired_count = optional(number, 1)
    task_role_arn = optional(string)
    environment   = optional(map(string), {})
    secrets       = optional(map(string), {})

    health_check_grace_seconds = optional(number)
    cluster_ports              = optional(set(number), [])
  }))
}

variable "otel" {
  description = "Starts the OpenTelemetry agent of the listed services; null leaves them unchanged."
  type = object({
    collector_endpoint = string
    environment        = string
    # Service name => module it belongs to (a, b, c or plataforma).
    services = map(string)
  })
  default = null
  validation {
    condition     = var.otel == null ? true : alltrue([for name in keys(var.otel.services) : contains(keys(var.services), name)])
    error_message = "Every service that sends telemetry must be a configured ECS service."
  }
}

variable "alb" {
  description = "Optional internal ALB routes; null leaves the current ECS services unchanged."
  type = object({
    listener_port                  = optional(number, 80)
    certificate_arn                = optional(string)
    access_logs_bucket             = optional(string)
    allowed_source_security_groups = optional(map(string), {})
    routes = map(object({
      path_patterns     = list(string)
      priority          = number
      health_check_path = optional(string, "/actuator/health/readiness")
    }))
  })
  default = null
  validation {
    condition     = var.alb == null ? true : alltrue([for name in keys(var.alb.routes) : contains(keys(var.services), name)])
    error_message = "Every ALB route must reference a configured ECS service."
  }
}

variable "data_connections" {
  description = "Data stores a service reaches, such as its database: the port is opened on both security groups."
  type = map(object({
    service           = string
    security_group_id = string
    port              = number
  }))
  default = {}
  validation {
    condition     = alltrue([for connection in values(var.data_connections) : contains(keys(var.services), connection.service)])
    error_message = "Every data connection must start at a configured ECS service."
  }
}

variable "alb_callers" {
  description = "Services that call the internal ALB themselves, such as identity-service to reach Keycloak."
  type        = set(string)
  default     = []
  validation {
    condition     = alltrue([for name in var.alb_callers : contains(keys(var.services), name)]) && (length(var.alb_callers) == 0 || var.alb != null)
    error_message = "Every caller must be a configured ECS service and needs the ALB."
  }
}

variable "bastion_security_group_id" {
  description = "Security group of the bastion, to reach the administration console of Keycloak through the ALB. Null opens nothing."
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
