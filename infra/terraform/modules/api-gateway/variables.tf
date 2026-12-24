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
  description = "Origin hostname and listener port of the internal ALB. With HTTPS the certificate must match the hostname; HTTP is for a QA without a domain, inside the private network."
  type        = string
  validation {
    condition     = can(regex("^https?://[a-zA-Z0-9.-]+(:[0-9]+)?$", var.backend_uri))
    error_message = "Provide an HTTP or HTTPS origin hostname and optional port, without a path."
  }
}
variable "backend_port" {
  type = number
  validation {
    condition     = var.backend_port >= 1 && var.backend_port <= 65535 && floor(var.backend_port) == var.backend_port && var.backend_port == try(tonumber(regex(":([0-9]+)$", var.backend_uri)[0]), startswith(var.backend_uri, "https://") ? 443 : 80)
    error_message = "The ALB listener port must match the URI port (443 for HTTPS and 80 for HTTP when omitted)."
  }
}
variable "allowed_origin" {
  description = "Explicit HTTPS browser origin for CORS, without a trailing slash. Null is the address of this API, for a web published through it."
  type        = string
  default     = null
  validation {
    condition     = var.allowed_origin == null ? true : can(regex("^https://[a-zA-Z0-9.-]+(:[0-9]+)?$", var.allowed_origin))
    error_message = "Provide one explicit HTTPS origin, without a path or trailing slash."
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

variable "throttle" {
  description = "Requests per second and burst that each method of the stage accepts."
  type = object({
    rate_limit  = number
    burst_limit = number
  })
  default = { rate_limit = 500, burst_limit = 1000 }
  validation {
    condition     = var.throttle.rate_limit > 0 && var.throttle.burst_limit > 0 && floor(var.throttle.burst_limit) == var.throttle.burst_limit
    error_message = "Use a positive rate and a positive whole burst."
  }
}

variable "public_routes" {
  description = "Routes that are called without a token: path to HTTP method."
  type        = map(string)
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
  validation {
    condition = alltrue([for path, method in var.public_routes :
      can(regex("^(/[A-Za-z0-9._-]+){2,3}$", path)) && contains(["GET", "POST"], method)
    ])
    error_message = "Public routes have two or three fixed segments and the method GET or POST."
  }
}

variable "web_path" {
  description = "First segment under which the web application is published. Null publishes no web."
  type        = string
  default     = null
  validation {
    condition     = var.web_path == null ? true : can(regex("^[a-z][a-z0-9-]*$", var.web_path)) && !contains(["v1", "oauth2", "actuator", "auth"], var.web_path)
    error_message = "Use one lower case segment that is not part of an API."
  }
}

variable "web_origin" {
  description = "Address of the S3 website that holds the files of the web, without a path. Required with web_path."
  type        = string
  default     = null
  validation {
    condition     = (var.web_origin == null) == (var.web_path == null) && (var.web_origin == null ? true : can(regex("^https?://[a-zA-Z0-9.-]+$", var.web_origin)))
    error_message = "Set web_origin together with web_path, as an address without a path."
  }
}

variable "keycloak_realm" {
  description = "Realm whose sign-in pages are published under /auth, served by the same ALB. Null publishes no Keycloak."
  type        = string
  default     = null
  validation {
    condition     = var.keycloak_realm == null ? true : can(regex("^[a-z][a-z0-9-]*$", var.keycloak_realm)) && var.keycloak_realm != "master"
    error_message = "Use the lower case name of a realm; the master realm is never published."
  }
}
