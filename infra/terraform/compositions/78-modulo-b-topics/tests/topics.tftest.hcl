mock_provider "kafka" {}

variables {
  kafka_bootstrap_servers = ["broker.example.invalid:9093"]
}

run "unapproved_topics_remain_disabled" {
  command = plan

  assert {
    condition     = length(output.topic_names) == 0
    error_message = "No B topic is approved for provisioning."
  }
  assert {
    condition     = output.relay_configuration.PEO == "false" && output.relay_configuration.ACA == "false"
    error_message = "Both service relays must remain disabled."
  }
}
