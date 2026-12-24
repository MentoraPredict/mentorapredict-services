variable "region" { type = string }
variable "name_prefix" { type = string }
variable "cluster_arn" { type = string }
variable "vpc_id" { type = string }
variable "vpc_cidr_block" { type = string }
variable "private_subnet_ids" {
  type = list(string)
  validation {
    condition     = length(distinct(var.private_subnet_ids)) >= 2
    error_message = "Provide at least two distinct private application subnets."
  }
}
variable "database_host" {
  description = "Existing PostgreSQL writer DNS name covered by its certificate."
  type        = string
}
variable "database_port" {
  type    = number
  default = 5432
}
variable "database_ca_path" {
  description = "Absolute path to the trusted RDS CA bundle available inside both task images."
  type        = string
  validation {
    condition     = startswith(var.database_ca_path, "/") && !strcontains(var.database_ca_path, "?") && !strcontains(var.database_ca_path, "&")
    error_message = "Provide an absolute certificate path safe for a JDBC URL."
  }
}
variable "database_security_group_id" { type = string }
variable "alb_listener_arn" { type = string }
variable "alb_security_group_id" { type = string }
variable "peo_listener_priority" {
  description = "Unused shared listener priority before the identity /v1/* rule (currently 10)."
  type        = number
  default     = 5
  validation {
    condition     = var.peo_listener_priority >= 1 && var.peo_listener_priority < 10 && floor(var.peo_listener_priority) == var.peo_listener_priority
    error_message = "Use an unused priority from 1 to 9, before the identity catch-all."
  }
}
variable "oidc_issuer_uri" {
  type = string
  validation {
    condition     = startswith(var.oidc_issuer_uri, "https://")
    error_message = "The PEO issuer must use HTTPS."
  }
}
variable "oidc_jwk_set_uri" {
  type = string
  validation {
    condition     = startswith(var.oidc_jwk_set_uri, "https://")
    error_message = "The PEO JWKS endpoint must use HTTPS."
  }
}
variable "oidc_audience" {
  type = string
  validation {
    condition     = length(trimspace(var.oidc_audience)) > 0
    error_message = "Provide the approved JWT audience."
  }
}
variable "image_uris" {
  description = "Existing ECR image digest URIs keyed by PEO and ACA."
  type        = map(string)
  validation {
    condition     = toset(keys(var.image_uris)) == toset(["PEO", "ACA"]) && alltrue([for image in values(var.image_uris) : can(regex("^[0-9]{12}\\.dkr\\.ecr\\.[a-z0-9-]+\\.amazonaws\\.com/[a-z0-9._/-]+@sha256:[a-f0-9]{64}$", image))])
    error_message = "Supply immutable ECR digests for PEO and ACA."
  }
}
variable "execution_role_arns" {
  type = map(string)
  validation {
    condition     = toset(keys(var.execution_role_arns)) == toset(["PEO", "ACA"]) && alltrue([for arn in values(var.execution_role_arns) : can(regex("^arn:aws[a-z-]*:iam::[0-9]{12}:role/.+$", arn))])
    error_message = "Supply both existing ECS execution role ARNs."
  }
}
variable "service_configuration" {
  description = "service_configuration output from 77-modulo-b-security."
  type = map(object({
    name          = string
    task_role_arn = string
    environment   = map(string)
    secrets       = map(string)
  }))
  validation {
    condition = try(toset(keys(var.service_configuration)) == toset(["PEO", "ACA"]) && alltrue([
      for service in values(var.service_configuration) :
      toset(keys(service.secrets)) == toset(["DB_PASSWORD", "DB_MIGRATION_PASSWORD"]) &&
      (toset(keys(service.environment)) == toset(["DB_USER", "DB_MIGRATION_USER"]) ||
      (service.name == "people-service" && toset(keys(service.environment)) == toset(["DB_USER", "DB_MIGRATION_USER", "PEO_CRYPTO_AWS_ENABLED", "PEO_CRYPTO_AWS_SECRET_ARN"]) && service.environment.PEO_CRYPTO_AWS_ENABLED == "true" && can(regex("^arn:aws[a-z-]*:secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:[A-Za-z0-9/_+=.@-]+$", service.environment.PEO_CRYPTO_AWS_SECRET_ARN)))) &&
      alltrue([for secret in values(service.secrets) : can(regex("^arn:aws[a-z-]*:secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:.+:password::$", secret))])
    ]) && var.service_configuration.PEO.environment.DB_USER == "peo_app" && var.service_configuration.PEO.environment.DB_MIGRATION_USER == "peo_migrator" && var.service_configuration.ACA.environment.DB_USER == "aca_app" && var.service_configuration.ACA.environment.DB_MIGRATION_USER == "aca_migrator", false)
    error_message = "Provide both per-service password references from composition 77."
  }
}
variable "https_egress_cidr" {
  description = "Approved HTTPS egress CIDR for AWS APIs and PEO JWKS; restrict to approved destinations or endpoints."
  type        = string
}
variable "authorization_valkey_secret_arn" {
  description = "Secret of 66-identity-data with the url of the Valkey of the authorization state. The execution role of PEO must be able to read it."
  type        = string
  validation {
    condition     = can(regex("^arn:aws[a-z-]*:secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:.+$", var.authorization_valkey_secret_arn))
    error_message = "Supply the ARN of the Valkey secret of identity-service."
  }
}
variable "authorization_valkey_security_group_id" {
  description = "Security group of that Valkey (66-identity-data)."
  type        = string
}
