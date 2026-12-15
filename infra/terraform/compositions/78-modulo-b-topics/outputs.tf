output "topic_names" {
  description = "Approved B-owned topics managed by this composition; empty until contracts are approved."
  value       = module.topics.topic_names
}
output "relay_configuration" {
  description = "Existing QA catalog relay defaults; the deployment layer must actually apply these values."
  value = {
    PEO = module.catalog.services.PEO.environment.PEO_EVENTS_RELAY_ENABLED
    ACA = module.catalog.services.ACA.environment.ACA_EVENTS_RELAY_ENABLED
  }
}
