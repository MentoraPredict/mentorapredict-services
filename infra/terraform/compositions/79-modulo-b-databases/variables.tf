variable "region" {
  type = string
}
variable "database_host" {
  description = "Existing private PostgreSQL writer DNS name, matching its TLS certificate."
  type        = string
}
variable "database_port" {
  type    = number
  default = 5432
}
variable "database_ca_path" {
  description = "Path to the trusted RDS CA bundle on the Terraform runner."
  type        = string
}
variable "master_secret_arn" {
  description = "Existing administrative secret containing username and password."
  type        = string
}
variable "service_secret_arns" {
  description = "Existing Secrets Manager ARNs, keyed by PEO and ACA, each with runtime and migration secrets containing a password JSON key."
  type = map(object({
    runtime   = string
    migration = string
  }))
  validation {
    condition = try(
      toset(keys(var.service_secret_arns)) == toset(["PEO", "ACA"]) &&
      alltrue([for secret in values(var.service_secret_arns) :
        can(regex("^arn:aws[a-z-]*:secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:.+", secret.runtime)) &&
        can(regex("^arn:aws[a-z-]*:secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:.+", secret.migration))
      ]) && length(distinct(flatten([for secret in values(var.service_secret_arns) : [secret.runtime, secret.migration]]))) == 4,
      false
    )
    error_message = "Supply four distinct Secrets Manager ARNs for PEO and ACA."
  }
}
