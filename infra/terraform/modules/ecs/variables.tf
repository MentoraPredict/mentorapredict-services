variable "name" {
  type = string
}

variable "service_name_prefix" {
  description = "Prefix of the ECS service names, such as mp-stg-use1-, so that they read like the ones of the brokers and Module C. The containers keep the bare name."
  type        = string
  default     = ""
}

variable "region" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "subnet_ids" {
  description = "Private application subnet IDs from the network composition."
  type        = list(string)
  validation {
    condition     = length(var.subnet_ids) >= 2 && length(distinct(var.subnet_ids)) == length(var.subnet_ids)
    error_message = "Provide at least two distinct private application subnets."
  }
}

variable "execution_role_arn" {
  description = "Existing ECS task execution role with ECR pull and CloudWatch Logs permissions."
  type        = string
  validation {
    condition     = can(regex("^arn:[^:]+:iam::[0-9]{12}:role/.+", var.execution_role_arn))
    error_message = "Provide the ARN of an existing IAM role."
  }
}

variable "services" {
  description = "Versioned services; task_role_arn is optional when the application needs no AWS permissions."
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
    # Seconds a new task has to start before the health checks of the load balancer count.
    health_check_grace_seconds = optional(number)
    # Ports its tasks use among themselves, as a cluster of Keycloak does with several tasks.
    cluster_ports = optional(set(number), [])
  }))
  validation {
    condition = alltrue([
      for name, service in var.services :
      can(regex("^[a-z][a-z0-9-]{0,30}$", name)) &&
      can(regex("^.+(:[^/:]+|@sha256:[a-f0-9]{64})$", service.image)) &&
      !endswith(lower(service.image), ":latest") &&
      service.port >= 1 && service.port <= 65535 && floor(service.port) == service.port &&
      contains(["http", "http2", "grpc"], service.protocol) &&
      service.desired_count >= 1 && floor(service.desired_count) == service.desired_count
    ])
    error_message = "Services must have valid names, explicitly versioned images, valid ports, protocols and desired counts."
  }
  validation {
    condition = alltrue([
      for service in values(var.services) : alltrue([
        for name, reference in service.secrets :
        can(regex("^arn:aws[a-z-]*:(secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:|ssm:[a-z0-9-]+:[0-9]{12}:parameter/).+", reference)) &&
        !contains(keys(service.environment), name)
      ])
    ])
    error_message = "Secrets must be ARNs of Secrets Manager secrets or SSM parameters, and cannot repeat an environment variable."
  }
}

variable "log_retention_days" {
  type    = number
  default = 30
}

variable "target_group_arns" {
  description = "Optional target groups keyed by service name."
  type        = map(string)
  default     = {}
  validation {
    condition     = alltrue([for name in keys(var.target_group_arns) : contains(keys(var.services), name)])
    error_message = "Every target group must reference a configured ECS service."
  }
}

variable "service_connections" {
  description = "Explicitly permitted TCP calls between ECS services, keyed by a stable name."
  type = map(object({
    source      = string
    destination = string
    port        = number
  }))
  default = {}
  validation {
    condition = alltrue([for connection in values(var.service_connections) :
      contains(keys(var.services), connection.source) && contains(keys(var.services), connection.destination) &&
      connection.source != connection.destination && connection.port >= 1 && connection.port <= 65535 && floor(connection.port) == connection.port
      ]) && length(distinct([for connection in values(var.service_connections) :
        "${connection.source}/${connection.destination}/${connection.port}"
    ])) == length(var.service_connections)
    error_message = "Connections must be unique, reference distinct configured services and use valid TCP ports."
  }
}

