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
variable "alb_arn" { type = string }
variable "alb_security_group_id" { type = string }
variable "backend_uri" { type = string }
variable "backend_port" { type = number }
variable "authorizer_package_path" {
  description = "ZIP of the authorizer, built with gradlew :services:api-authorizer:lambdaZip."
  type        = string
}
variable "authorizer_role_arn" {
  description = "Existing IAM role of the function."
  type        = string
}
variable "authorizer_secret_arn" {
  description = "Existing secret with valkeyUrl and usageKey."
  type        = string
}
variable "valkey_security_group_id" { type = string }
variable "trusted_issuers" {
  description = "Trusted token issuers, keyed by the exact iss value."
  type = map(object({
    jwks_uri             = string
    audience             = string
    max_lifetime_seconds = number
  }))
}
variable "public_routes" {
  type = map(string)
  default = {
    "/v1/login-methods"      = "GET"
    "/oauth2/jwks"           = "GET"
    "/v1/emergency-sessions" = "POST"
    "/v1/sessions"           = "POST"
    "/v1/sessions/renewal"   = "POST"
    "/v1/sessions/closure"   = "POST"
  }
}
variable "enable_default_endpoint" {
  type    = bool
  default = false
}
variable "allowed_origin" { type = string }
variable "usage_plans" {
  type = map(object({
    rate_limit   = number
    burst_limit  = number
    quota_limit  = optional(number)
    quota_period = optional(string, "MONTH")
  }))
  default = {}
}
variable "api_key_plan_bindings" {
  type = map(object({
    api_key_id = string
    plan       = string
  }))
  default = {}
}
variable "stage_name" {
  type    = string
  default = "qa"
}
