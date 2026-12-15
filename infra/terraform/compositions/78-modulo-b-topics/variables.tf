variable "kafka_bootstrap_servers" {
  description = "TLS-enabled existing Kafka bootstrap endpoints, reachable privately from Terraform."
  type        = list(string)
  validation {
    condition     = length(var.kafka_bootstrap_servers) > 0 && alltrue([for endpoint in var.kafka_bootstrap_servers : can(regex("^[^ :]+:[0-9]+$", endpoint))])
    error_message = "Supply at least one existing host:port Kafka endpoint."
  }
}
