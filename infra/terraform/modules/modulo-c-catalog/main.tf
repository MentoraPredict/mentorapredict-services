terraform {
  required_version = ">= 1.10.0, < 2.0.0"
}

locals {
  topic_contract = jsondecode(file("${path.module}/../../../../libs/contracts/events/module-c-topics.json"))
  service_topic_contract = jsondecode(file("${path.module}/../../../../libs/contracts/events/module-c-service-topics.json")).services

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
      consumed_topics = local.service_topic_contract[lower(code)].consumes
      topics = distinct(concat(
        local.service_topic_contract[lower(code)].produces,
        local.service_topic_contract[lower(code)].consumes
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
      consumers = [
        for code, service in local.service_topic_contract :
        upper(code) if contains(service.consumes, topic.topic)
      ]
    }
  }
}

output "services" {
  description = "Module C service catalogue with explicit producer and consumer topic permissions."
  value       = local.services
}

output "topics" {
  description = "Only the 17 Module C-owned topics from the canonical contract, including ownership and schema metadata."
  value       = local.topics
}
