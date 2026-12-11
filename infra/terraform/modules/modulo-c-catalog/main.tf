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
    CNT = {
      name           = "content-service"
      level          = 1
      database_name  = "contenido_db"
      valkey_enabled = true
      s3_enabled     = true
      extensions     = ["pgcrypto"]
    }
    ASG = {
      name           = "assignment-service"
      level          = 1
      database_name  = "tareas_db"
      valkey_enabled = false
      s3_enabled     = true
      extensions     = ["pgcrypto"]
    }
    CUE = {
      name           = "quiz-service"
      level          = 1
      database_name  = "cuestionarios_db"
      valkey_enabled = false
      s3_enabled     = false
      extensions     = ["pgcrypto"]
    }
    GRD = {
      name           = "grading-service"
      level          = 1
      database_name  = "calificaciones_db"
      valkey_enabled = false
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
    ATC = {
      name           = "attendance-compliance-service"
      level          = 2
      database_name  = "cumplimiento_db"
      valkey_enabled = false
      s3_enabled     = false
      extensions     = ["pgcrypto"]
    }
    ANL = {
      name           = "analytics-service"
      level          = 2
      database_name  = "analitica_db"
      valkey_enabled = false
      s3_enabled     = true
      extensions     = ["pgcrypto"]
    }
    RPT = {
      name           = "reporting-service"
      level          = 2
      database_name  = "reportes_db"
      valkey_enabled = false
      s3_enabled     = true
      extensions     = ["pgcrypto"]
    }
    RSK = {
      name           = "risk-service"
      level          = 2
      database_name  = "riesgo_db"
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

  topics = {
    for topic in local.topic_contract.topics :
    topic.topic => {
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
  }
}

output "services" {
  description = "Module C service catalogue with explicit producer, direct-consumer and lake-ingestion topic permissions."
  value       = local.services
}

output "topics" {
  description = "Only the 17 Module C-owned topics from the canonical contract, including ownership, restricted readers and schema metadata."
  value       = local.topics
}
