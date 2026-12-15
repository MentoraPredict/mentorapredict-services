output "service_configuration" {
  description = "ECS secret references, nonsecret database usernames and existing task role ARNs for the deployment layer."
  value       = local.services
}
output "execution_secret_policies" {
  description = "Per-service policies for existing ECS execution roles; not attached unless explicitly enabled."
  value       = local.policy_documents
}
output "service_iam_isolation" {
  description = "Whether execution role names and task role ARNs are distinct. Does not prove effective IAM permissions."
  value       = var.execution_roles.PEO != var.execution_roles.ACA && var.task_role_arns.PEO != var.task_role_arns.ACA
}
output "peo_crypto_policy" {
  description = "PEO task policy for review; attachment is opt-in."
  value       = local.peo_crypto_policy
}
