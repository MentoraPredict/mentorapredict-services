terraform {
  required_version = ">= 1.10.0, < 2.0.0"
}

locals {
  topic_contract         = jsondecode(file("${path.module}/../../../../libs/contracts/events/module-c-topics.json"))
  service_topic_catalog  = jsondecode(file("${path.module}/../../../../libs/contracts/events/module-c-service-topics.json"))
  service_topic_contract = local.service_topic_catalog.services
  restricted_reads       = local.service_topic_catalog.restrictedReads
  lake_ingestion         = local.service_topic_catalog.lakeIngestion

  service_definitions = {
    AUL = {
      name           = "classroom-service"
      level          = 1
      database_name  = "aula_db"
      valkey_enabled = true
      s3_enabled     = false
      extensions     = ["pgcrypto"]
    }
    ATT = {
      name           = "attendance-service"
      level          = 1
      database_name  = "asistencia_db"
      valkey_enabled = false
      s3_enabled     = false
      extensions     = ["pgcrypto"]
    }
  }

  services = {
    for code, service in local.service_definitions :
    code => merge(service, {
      produced_topics = local.service_topic_contract[lower(code)].produces
      consumed_topics = [
        for topic in local.service_topic_contract[lower(code)].consumes :
        topic
        if !contains(keys(local.restricted_reads), topic) ||
        contains(lookup(local.restricted_reads, topic, []), lower(code))
      ]
      lake_ingestion_topics = lookup(local.lake_ingestion, lower(code), [])
      topics = distinct(concat(
        local.service_topic_contract[lower(code)].produces,
        [
          for topic in local.service_topic_contract[lower(code)].consumes :
          topic
          if !contains(keys(local.restricted_reads), topic) ||
          contains(lookup(local.restricted_reads, topic, []), lower(code))
        ],
        lookup(local.lake_ingestion, lower(code), [])
      ))
    })
  }

  enabled_topic_names = toset(flatten([
    for service in values(local.services) : concat(service.produced_topics, service.consumed_topics)
  ]))
  topics = {
    for topic in local.topic_contract.topics : topic.topic => {
      partitions         = topic.partitions
      replication_factor = 3
      retention_ms       = topic.retentionDays * 86400000
      cleanup_policy     = "delete"
      producer           = topic.producer
      aggregate          = topic.aggregate
      partition_key      = topic.partitionKey
      schema             = topic.schema
      schema_status      = topic.schemaStatus
      restricted_readers = lookup(local.restricted_reads, topic.topic, [])
      consumers = [
        for code, service in local.services :
        upper(code) if contains(service.consumed_topics, topic.topic)
      ]
      lake_ingestion_consumers = [
        for code, service in local.services :
        upper(code) if contains(service.lake_ingestion_topics, topic.topic)
      ]
    }
    if contains(local.enabled_topic_names, topic.topic)
  }
}

output "services" {
  description = "Module C service catalogue with explicit producer, direct-consumer and lake-ingestion topic permissions."
  value       = local.services
}

output "topics" {
  description = "Only the Module C-owned topics required by the currently enabled AUL and ATT services, with ownership and schema metadata."
  value       = local.topics
}
