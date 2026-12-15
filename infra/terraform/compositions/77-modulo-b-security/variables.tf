variable "region" {
  type = string
  validation {
    condition     = can(regex("^[a-z]{2}(-gov)?-[a-z]+-[0-9]+$", var.region))
    error_message = "Provide an AWS region."
  }
}
variable "peo_crypto_secret_arn" {
  description = "Optional existing Secrets Manager authority for PEO encryption."
  type        = string
  default     = ""
  validation {
    condition     = var.peo_crypto_secret_arn == "" || can(regex("^arn:aws[a-z-]*:secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:[A-Za-z0-9/_+=.@-]+$", var.peo_crypto_secret_arn))
    error_message = "Provide a full Secrets Manager ARN."
  }
}
variable "attach_peo_crypto_policy" {
  description = "Attach the PEO task policy after IAM owner review."
  type        = bool
  default     = false
}
variable "peo_crypto_kms_key_arn" {
  description = "Optional customer-managed KMS key protecting the PEO authority."
  type        = string
  default     = ""
  validation {
    condition     = var.peo_crypto_kms_key_arn == "" || can(regex("^arn:aws[a-z-]*:kms:[a-z0-9-]+:[0-9]{12}:key/[A-Za-z0-9-]+$", var.peo_crypto_kms_key_arn))
    error_message = "Provide a KMS key ARN."
  }
}
variable "secret_arns" {
  description = "Existing Secrets Manager secrets, containing a password JSON field, as supplied to composition 79."
  type = map(object({
    runtime   = string
    migration = string
  }))
  validation {
    condition = try(toset(keys(var.secret_arns)) == toset(["PEO", "ACA"]) &&
      alltrue([for item in values(var.secret_arns) :
        can(regex("^arn:aws[a-z-]*:secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:[A-Za-z0-9/_+=.@-]+$", item.runtime)) &&
        can(regex("^arn:aws[a-z-]*:secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:[A-Za-z0-9/_+=.@-]+$", item.migration))
    ]) && length(distinct(flatten([for item in values(var.secret_arns) : [item.runtime, item.migration]]))) == 4, false)
    error_message = "Supply four distinct full Secrets Manager ARNs for PEO and ACA."
  }
}
variable "execution_roles" {
  description = "Existing ECS execution role names keyed by PEO and ACA."
  type        = map(string)
  validation {
    condition     = toset(keys(var.execution_roles)) == toset(["PEO", "ACA"]) && alltrue([for name in values(var.execution_roles) : can(regex("^[A-Za-z0-9_+=,.@-]{1,64}$", name))])
    error_message = "Supply existing IAM execution role names for PEO and ACA."
  }
}
variable "task_role_arns" {
  description = "Existing application task role ARNs; no task-role permissions are created here."
  type        = map(string)
  validation {
    condition     = toset(keys(var.task_role_arns)) == toset(["PEO", "ACA"]) && alltrue([for arn in values(var.task_role_arns) : can(regex("^arn:aws[a-z-]*:iam::[0-9]{12}:role/.+$", arn))])
    error_message = "Supply an existing task role ARN for each service."
  }
}
variable "kms_key_arns" {
  description = "Optional existing customer-managed Secrets Manager KMS key per service; null for AWS-managed keys."
  type        = map(string)
  default     = {}
  validation {
    condition = alltrue([for code, arn in var.kms_key_arns :
      contains(["PEO", "ACA"], code) && can(regex("^arn:aws[a-z-]*:kms:[a-z0-9-]+:[0-9]{12}:key/[A-Za-z0-9-]+$", arn))
    ])
    error_message = "Use existing KMS key ARNs keyed by PEO or ACA."
  }
}
variable "attach_execution_policies" {
  description = "Attach narrowly scoped inline policies to the supplied existing execution roles. Disabled until IAM owner approval."
  type        = bool
  default     = false
}
variable "allow_shared_lab_role" {
  description = "Acknowledge that a shared Learner Lab role cannot enforce per-service IAM isolation."
  type        = bool
  default     = false
}

variable "lab_environment" {
  description = "Must be qa when the synthetic Learner Lab role exception is enabled."
  type        = string
  default     = ""
}
