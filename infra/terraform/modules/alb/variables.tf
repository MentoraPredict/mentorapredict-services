variable "name" { type = string }
variable "vpc_id" { type = string }
variable "subnet_ids" {
  description = "Private application subnet IDs in distinct availability zones."
  type        = list(string)
  validation {
    condition     = length(var.subnet_ids) >= 2 && length(distinct(var.subnet_ids)) == length(var.subnet_ids)
    error_message = "Provide at least two distinct private subnets."
  }
}
variable "listener_port" {
  type    = number
  default = 80
  validation {
    condition     = var.listener_port >= 1 && var.listener_port <= 65535 && floor(var.listener_port) == var.listener_port
    error_message = "The listener port must be between 1 and 65535."
  }
}
variable "certificate_arn" {
  description = "ACM certificate ARN for HTTPS. Null uses HTTP for the private lab test."
  type        = string
  default     = null
}
variable "allowed_source_security_groups" {
  description = "Trusted VPC Link, CloudFront VPC origin or test client security groups, keyed by stable name."
  type        = map(string)
  default     = {}
}
variable "access_logs_bucket" {
  description = <<-EOT
    Existing bucket for the access logs; null leaves them off. It is created outside Terraform, as
    the laboratory denies reading the Object Lock setting that aws_s3_bucket needs. It needs SSE-S3
    encryption and a policy that lets logdelivery.elasticloadbalancing.amazonaws.com put objects.
  EOT
  type        = string
  default     = null
}
variable "services" {
  description = "Routing and health checks keyed by ECS service name."
  type = map(object({
    port              = number
    path_patterns     = list(string)
    priority          = number
    health_check_path = optional(string, "/actuator/health/readiness")
  }))
  validation {
    condition = length(var.services) > 0 && length(distinct([for service in values(var.services) : service.priority])) == length(var.services) && alltrue([
      for name, service in var.services :
      can(regex("^[a-z][a-z0-9-]{0,30}$", name)) && service.port >= 1 && service.port <= 65535 && floor(service.port) == service.port &&
      service.priority >= 1 && service.priority <= 50000 && floor(service.priority) == service.priority &&
      length(service.path_patterns) >= 1 && length(service.path_patterns) <= 5 &&
      alltrue([for pattern in service.path_patterns : startswith(pattern, "/")]) && startswith(service.health_check_path, "/")
    ])
    error_message = "Provide services with valid ports, distinct listener priorities and path patterns."
  }
}
