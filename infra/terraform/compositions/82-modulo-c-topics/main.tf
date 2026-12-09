provider "kafka" {
  bootstrap_servers = [for broker in split(",", var.kafka_bootstrap_brokers) : trimspace(broker)]
  tls_enabled       = var.kafka_tls_enabled
  sasl_mechanism    = var.kafka_iam_auth_enabled ? "aws-iam" : null
  sasl_aws_region   = var.kafka_iam_auth_enabled ? var.region : null
  sasl_aws_role_arn = var.kafka_iam_role_arn
}

check "kafka_iam_configuration" {
  assert {
    condition = !var.kafka_iam_auth_enabled || (
      var.kafka_tls_enabled &&
      alltrue([for broker in split(",", var.kafka_bootstrap_brokers) : endswith(trimspace(broker), ":9098")])
    )
    error_message = "MSK IAM requires TLS and the IAM listener on port 9098."
  }
}

module "catalog" {
  source = "../../modules/modulo-c-catalog"
}

module "topics" {
  source = "../../modules/modulo-c-topics"

  topics = {
    for name, topic in module.catalog.topics :
    name => merge(topic, { replication_factor = var.kafka_replication_factor })
  }
}
