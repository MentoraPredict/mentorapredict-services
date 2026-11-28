variable "name" {
  type = string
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
  }))
  validation {
    condition = length(var.services) > 0 && alltrue([
      for name, service in var.services :
      can(regex("^[a-z][a-z0-9-]{0,30}$", name)) &&
      can(regex("^.+(:[^/:]+|@sha256:[a-f0-9]{64})$", service.image)) &&
      !endswith(lower(service.image), ":latest") &&
      service.port >= 1 && service.port <= 65535 && floor(service.port) == service.port &&
      contains(["http", "http2", "grpc"], service.protocol) &&
      service.desired_count >= 1 && floor(service.desired_count) == service.desired_count
    ])
    error_message = "Provide named services with explicitly versioned images, valid ports, protocols and desired counts."
  }
}

variable "log_retention_days" {
  type    = number
  default = 30
}

