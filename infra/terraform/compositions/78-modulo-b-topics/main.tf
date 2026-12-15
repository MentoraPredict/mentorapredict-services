# The current 62-brokers listener is plaintext. A TLS-capable existing broker
# must be supplied before a future approved topic can be provisioned.
provider "kafka" {
  bootstrap_servers = var.kafka_bootstrap_servers
  tls_enabled       = true
}

module "catalog" {
  source = "../../modules/modulo-b-catalog"
}

locals {
  # No B event contract, topic ownership, retention, partition count or
  # consumer list has been approved. Add entries only after reconciliation.
  approved_topics = {}
}

module "topics" {
  source = "../../modules/modulo-c-topics"
  topics = local.approved_topics
}
