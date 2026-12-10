output "rds_address" {
  description = "Writer endpoint of the shared Module C PostgreSQL instance."
  value       = module.data.rds_address
}
output "rds_port" {
  description = "Port of the shared Module C PostgreSQL instance."
  value       = module.data.rds_port
}
output "rds_arn" {
  description = "ARN of the Module C PostgreSQL instance for production backups."
  value       = module.data.rds_arn
}
output "rds_security_group_id" {
  description = "Security group protecting the Module C PostgreSQL instance."
  value       = module.data.rds_security_group_id
}
output "rds_master_secret_arn" {
  description = "ARN of the RDS-managed master user secret."
  value       = module.data.rds_master_secret_arn
}
output "valkey_endpoint" {
  description = "Primary endpoint of the Module C Valkey replication group."
  value       = module.data.valkey_endpoint
}
output "valkey_port" {
  description = "TLS port of the Module C Valkey replication group."
  value       = module.data.valkey_port
}
output "valkey_secret_arn" {
  description = "ARN of the secret that stores the Valkey auth token."
  value       = module.data.valkey_secret_arn
}
output "valkey_security_group_id" {
  description = "Security group protecting the Module C Valkey cache."
  value       = module.data.valkey_security_group_id
}
output "data_kms_key_arn" {
  description = "C-owned KMS key ARN used to encrypt Module C data resources and the Valkey secret."
  value       = module.data.kms_key_arn
}
output "ssm_prefix" {
  description = "SSM Parameter Store prefix for Module C endpoints."
  value       = var.ssm_prefix
}
output "service_role_names" {
  description = "Created ECS task role names keyed by Module C service code; null when an existing role is reused."
  value       = { for code, service in module.service : code => service.role_name }
}
output "service_role_arns" {
  description = "ECS task role ARNs keyed by service code for tasks running on the shared Module A Fargate cluster."
  value       = { for code, service in module.service : code => service.role_arn }
}
output "service_secret_arns" {
  description = "Runtime database secret ARNs keyed by service code."
  value       = { for code, service in module.service : code => service.db_secret_arn }
}
output "service_owner_secret_arns" {
  description = "Migration secret ARNs required by the current Flyway-at-startup application configuration. Replace with a dedicated migration task to remove runtime access."
  value       = { for code, service in module.service : code => service.db_owner_secret_arn }
}
output "service_kms_key_arns" {
  description = "Service KMS key ARNs keyed by service code."
  value       = { for code, service in module.service : code => service.kms_key_arn }
}
output "service_produced_topics" {
  description = "Exact produced topic lists keyed by Module C service code."
  value       = { for code, service in module.service : code => service.produced_topics }
}
output "service_consumed_topics" {
  description = "Exact direct-consumer topic lists keyed by Module C service code."
  value       = { for code, service in module.service : code => service.consumed_topics }
}
output "service_lake_ingestion_topics" {
  description = "Restricted topic lists for approved lake-ingestion paths, keyed by service code."
  value       = { for code, service in module.service : code => service.lake_ingestion_topics }
}
output "replicas_min" {
  description = "Minimum replicas derived from the service catalogue criticality level."
  value       = { for code, service in module.service : code => service.replicas_min }
}
output "topics" {
  description = "Kafka topic settings keyed by topic name."
  value       = module.catalog.topics
}
output "topic_access" {
  description = "Per-service producer, direct-consumer and lake-ingestion topic contract."
  value = {
    for code, service in module.catalog.services : code => {
      produced       = service.produced_topics
      consumed       = service.consumed_topics
      lake_ingestion = service.lake_ingestion_topics
    }
  }
}
output "topic_names" {
  description = "Kafka topic names owned by Module C."
  value       = sort(keys(module.catalog.topics))
}
output "backup_vault_arns" {
  description = "Production-only Module C backup vault ARNs; empty in QA."
  value = var.environment == "production" ? {
    primary = aws_backup_vault.primary[0].arn
    monthly = aws_backup_vault.monthly[0].arn
  } : {}
}
