output "role_arn" {
  description = "ARN of the ECS task role assumed by the Fargate service, or the reused task role."
  value       = local.service_role_arn
}

output "role_name" {
  description = "Name of the created ECS task role, or null when an existing role is reused."
  value       = try(aws_iam_role.service[0].name, null)
}

output "policy_arn" {
  description = "ARN of the least-privilege IAM policy, or null when an existing role is reused."
  value       = try(aws_iam_policy.service[0].arn, null)
}

output "db_secret_arn" {
  description = "ARN of the service runtime database secret."
  value       = aws_secretsmanager_secret.db.arn
}

output "db_owner_secret_arn" {
  description = "ARN of the service migration database secret."
  value       = aws_secretsmanager_secret.db_owner.arn
}

output "kms_key_arn" {
  description = "ARN of the service KMS key."
  value       = aws_kms_key.service.arn
}

output "produced_topics" {
  description = "Explicit topics this service produces."
  value       = var.produced_topics
}

output "consumed_topics" {
  description = "Explicit topics this service consumes directly."
  value       = var.consumed_topics
}

output "lake_ingestion_topics" {
  description = "Restricted topics available only through the approved lake-ingestion path."
  value       = var.lake_ingestion_topics
}

output "replicas_min" {
  description = "Minimum replicas derived from the service level."
  value       = local.replicas_min
}
