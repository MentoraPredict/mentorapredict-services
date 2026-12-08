provider "kafka" {
  bootstrap_servers = [var.kafka_bootstrap_brokers]
  tls_enabled       = var.kafka_tls_enabled
}

module "catalog" {
  source = "../../modules/modulo-c-catalog"
}

module "topics" {
  source = "../../modules/modulo-c-topics"

  # QA runs one Kafka node on the 62-brokers composition, so the replication
  # factor of the catalogue (three) is overridden. Production keeps three.
  topics = {
    for name, topic in module.catalog.topics :
    name => merge(topic, { replication_factor = var.kafka_replication_factor })
  }
}
