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
variable "throttle" {
  description = "Requests per second and burst that each method of the stage accepts."
  type = object({
    rate_limit  = number
    burst_limit = number
  })
  default = { rate_limit = 500, burst_limit = 1000 }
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
