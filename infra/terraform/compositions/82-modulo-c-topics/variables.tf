variable "region" {
  description = "AWS region of the QA Kafka node."
  type        = string
  default     = "us-east-1"
}

variable "kafka_bootstrap_brokers" {
  description = "Plaintext bootstrap servers of the QA Kafka node, for example the NLB address on port 9092."
  type        = string
}

variable "kafka_tls_enabled" {
  description = "Connect over TLS. QA has no TLS yet; production enables it with MSK."
  type        = bool
  default     = false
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
