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
variable "identity_issuer" {
  description = "The iss of the tokens of identity-service, its IDN_ISSUER. Its key set is read through this gateway."
  type        = string
}
variable "additional_trusted_issuers" {
  description = "Other token issuers, keyed by the exact iss value. Keycloak only while its tokens are in use."
  type = map(object({
    jwks_uri             = string
    audience             = string
    max_lifetime_seconds = number
  }))
  default = {}
}
variable "public_base_url" {
  description = "HTTPS address of the API with its path, once it has a domain. Null is the address of API Gateway."
  type        = string
  default     = null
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
    # Sign-in on the page of a provider: the browser goes there and back without a token.
    "/v1/redirect-sign-ins"          = "GET"
    "/v1/redirect-sign-ins/callback" = "GET"
    "/v1/redirect-sign-ins/sessions" = "POST"
  }
}
variable "enable_default_endpoint" {
  type    = bool
  default = false
}
variable "allowed_origin" {
  description = "Origin of the web when it is published elsewhere. Null is the address of this API."
  type        = string
  default     = null
}
variable "keycloak_realm" {
  description = "Realm whose sign-in pages are published under /auth. Null publishes no Keycloak."
  type        = string
  default     = null
}

variable "web_path" {
  description = "Segment under which the web is published through this API."
  type        = string
  default     = null
}
variable "web_origin" {
  description = "S3 website that holds the files of the web, created by scripts/qa-web-bucket.ps1."
  type        = string
  default     = null
}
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

variable "environment" {
  description = "Environment of the resources, which also names them."
  type        = string
  default     = "staging"
  validation {
    condition     = contains(["staging", "produccion"], var.environment)
    error_message = "Use staging or produccion."
  }
}
