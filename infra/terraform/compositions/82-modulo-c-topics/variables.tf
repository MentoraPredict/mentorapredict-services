variable "region" {
  description = "AWS region of the selected Kafka cluster."
  type        = string
  default     = "us-east-1"
}
variable "kafka_bootstrap_brokers" {
  description = "Kafka bootstrap brokers, comma-separated when the cluster has multiple brokers."
  type        = string
}
variable "kafka_tls_enabled" {
  description = "Connect over TLS. QA uses plaintext; production uses TLS with IAM."
  type        = bool
  default     = false
}
variable "kafka_iam_auth_enabled" {
  description = "Use AWS MSK IAM SASL authentication."
  type        = bool
  default     = false
}
variable "kafka_iam_role_arn" {
  description = "Optional role assumed by the Terraform Kafka provider. If null, the provider uses the current AWS credential chain."
  type        = string
  default     = null
  nullable    = true
}
variable "kafka_replication_factor" {
  description = "Replication factor for Module C topics. QA has one broker; production uses three."
  type        = number
  default     = 1
  validation {
    condition     = contains([1, 2, 3], var.kafka_replication_factor)
    error_message = "kafka_replication_factor must be 1, 2 or 3."
  }
}
