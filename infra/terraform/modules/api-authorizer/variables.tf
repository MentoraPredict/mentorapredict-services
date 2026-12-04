variable "name" { type = string }
variable "vpc_id" { type = string }
variable "subnet_ids" {
  description = "Private subnets with a route to Secrets Manager."
  type        = list(string)
  validation {
    condition     = length(var.subnet_ids) >= 2
    error_message = "Provide at least two private subnet IDs."
  }
}
variable "package_path" {
  description = "ZIP built with gradlew :services:api-authorizer:lambdaZip."
  type        = string
}
variable "role_arn" {
  description = "Existing role that can run in a VPC, write logs and read the secret. The module creates no roles."
  type        = string
  validation {
    condition     = can(regex("^arn:[^:]+:iam::[0-9]{12}:role/.+", var.role_arn))
    error_message = "Provide the ARN of an existing IAM role."
  }
}
variable "secret_arn" {
  description = "Existing secret: a JSON object with valkeyUrl and usageKey. Its value never goes through Terraform."
  type        = string
  validation {
    condition     = can(regex("^arn:[^:]+:secretsmanager:[^:]+:[0-9]{12}:secret:.+", var.secret_arn))
    error_message = "Provide the ARN of an existing secret."
  }
}
variable "valkey_security_group_id" { type = string }
variable "valkey_port" {
  type    = number
  default = 6379
}
variable "alb_security_group_id" {
  description = "Internal ALB through which the key set of identity-service is read."
  type        = string
}
variable "alb_port" {
  type    = number
  default = 443
}
variable "trusted_issuers" {
  description = "Trusted token issuers, keyed by the exact iss value. Keycloak is listed only while its tokens are in use."
  type = map(object({
    jwks_uri             = string
    audience             = string
    max_lifetime_seconds = number
  }))
  validation {
    condition = length(var.trusted_issuers) > 0 && alltrue([for settings in values(var.trusted_issuers) :
      startswith(settings.jwks_uri, "https://") && length(settings.audience) > 0 &&
      settings.max_lifetime_seconds >= 1 && settings.max_lifetime_seconds <= 300
    ])
    error_message = "List at least one issuer with an HTTPS key set, an audience and a lifetime of at most 300 seconds."
  }
}
variable "memory_size" {
  type    = number
  default = 1024
}
variable "log_retention_days" {
  type    = number
  default = 30
}
