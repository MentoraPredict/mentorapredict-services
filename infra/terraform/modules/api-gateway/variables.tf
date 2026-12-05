variable "name" { type = string }
variable "region" { type = string }
variable "vpc_id" { type = string }
variable "subnet_ids" {
  description = "Private subnets for VPC Link v2."
  type        = list(string)
  validation {
    condition     = length(var.subnet_ids) >= 2 && length(distinct(var.subnet_ids)) == length(var.subnet_ids)
    error_message = "Provide at least two distinct private subnet IDs."
  }
}
variable "alb_arn" { type = string }
variable "alb_security_group_id" { type = string }
variable "backend_uri" {
  description = "HTTPS origin hostname and listener port; the certificate must match this hostname."
  type        = string
  validation {
    condition     = can(regex("^https://[a-zA-Z0-9.-]+(:[0-9]+)?$", var.backend_uri))
    error_message = "Provide an HTTPS origin hostname and optional port, without a path."
  }
}
variable "backend_port" {
  type = number
  validation {
    condition     = var.backend_port >= 1 && var.backend_port <= 65535 && floor(var.backend_port) == var.backend_port && var.backend_port == try(tonumber(regex(":([0-9]+)$", var.backend_uri)[0]), 443)
    error_message = "The ALB listener port must match the HTTPS URI port (443 when omitted)."
  }
}
variable "allowed_origin" {
  description = "Explicit HTTPS browser origin for CORS, without a trailing slash."
  type        = string
  validation {
    condition     = can(regex("^https://[a-zA-Z0-9.-]+(:[0-9]+)?$", var.allowed_origin))
    error_message = "Provide one explicit HTTPS origin, without a path or trailing slash."
  }
}
variable "authorizer_lambda_arn" {
  description = "Lambda authorizer implementing the authorizer contract of identity-service."
  type        = string
  validation {
    condition     = can(regex("^arn:[^:]+:lambda:[^:]+:[0-9]{12}:function:.+", var.authorizer_lambda_arn))
    error_message = "Provide the ARN of an existing Lambda authorizer."
  }
}
variable "enable_default_endpoint" {
  description = "Enable the default execute-api endpoint only after the WAF protection from MPC-550 is in place."
  type        = bool
  default     = false
}
variable "stage_name" {
  type    = string
  default = "qa"
  validation {
    condition     = can(regex("^[A-Za-z0-9_-]{1,128}$", var.stage_name))
    error_message = "Use a valid API Gateway stage name."
  }
}

variable "usage_plans" {
  description = "Usage plan tiers; API keys are provisioned separately."
  type = map(object({
    rate_limit   = number
    burst_limit  = number
    quota_limit  = optional(number)
    quota_period = optional(string, "MONTH")
  }))
  default = {}
  validation {
    condition = alltrue([for plan in values(var.usage_plans) :
      plan.rate_limit > 0 && plan.burst_limit > 0 && floor(plan.burst_limit) == plan.burst_limit &&
      (plan.quota_limit == null ? true : plan.quota_limit > 0 && floor(plan.quota_limit) == plan.quota_limit) &&
      contains(["DAY", "WEEK", "MONTH"], plan.quota_period)
    ])
    error_message = "Plans require positive rates and bursts and an optional positive quota with a valid period."
  }
}

variable "api_key_plan_bindings" {
  description = "Existing API key IDs and their usage plan names; never provide key values here."
  type = map(object({
    api_key_id = string
    plan       = string
  }))
  default = {}
  validation {
    condition = alltrue([for binding in values(var.api_key_plan_bindings) :
      length(trimspace(binding.api_key_id)) > 0 && contains(keys(var.usage_plans), binding.plan)
    ]) && length(distinct([for binding in values(var.api_key_plan_bindings) : binding.api_key_id])) == length(var.api_key_plan_bindings)
    error_message = "Each API key ID must be unique and reference an existing plan."
  }
}

variable "public_routes" {
  description = "Routes published without authorizer or API key: path to HTTP method."
  type        = map(string)
  default = {
    "/v1/login-methods"      = "GET"
    "/oauth2/jwks"           = "GET"
    "/v1/emergency-sessions" = "POST"
    "/v1/sessions"           = "POST"
    "/v1/sessions/renewal"   = "POST"
    "/v1/sessions/closure"   = "POST"
  }
  validation {
    condition = alltrue([for path, method in var.public_routes :
      can(regex("^(/[A-Za-z0-9._-]+){2,3}$", path)) && contains(["GET", "POST"], method)
    ])
    error_message = "Public routes have two or three fixed segments and the method GET or POST."
  }
}
