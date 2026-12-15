provider "aws" {
  region = var.region
}

module "catalog" {
  source = "../../modules/modulo-b-catalog"
}

locals {
  # ECS retrieves these at task start using the execution role, not the task role.
  services = {
    for code, service in module.catalog.services : code => {
      name          = service.name
      task_role_arn = var.task_role_arns[code]
      environment = merge({
        DB_USER           = service.database_app_role
        DB_MIGRATION_USER = service.database_owner_role
        }, code == "PEO" && var.peo_crypto_secret_arn != "" ? {
        PEO_CRYPTO_AWS_ENABLED    = "true"
        PEO_CRYPTO_AWS_SECRET_ARN = var.peo_crypto_secret_arn
      } : {})
      secrets = {
        DB_PASSWORD           = "${var.secret_arns[code].runtime}:password::"
        DB_MIGRATION_PASSWORD = "${var.secret_arns[code].migration}:password::"
      }
    }
  }
  policy_documents = {
    for code, secrets in var.secret_arns : code => jsonencode({
      Version = "2012-10-17"
      Statement = concat([{
        Sid      = "ReadOwnDatabaseSecrets"
        Effect   = "Allow"
        Action   = ["secretsmanager:GetSecretValue"]
        Resource = [secrets.runtime, secrets.migration]
        }], contains(keys(var.kms_key_arns), code) ? [{
        Sid      = "DecryptOwnSecretsThroughSecretsManager"
        Effect   = "Allow"
        Action   = ["kms:Decrypt"]
        Resource = [var.kms_key_arns[code]]
        Condition = {
          StringEquals = {
            "kms:ViaService"                  = "secretsmanager.${var.region}.amazonaws.com"
            "kms:EncryptionContext:SecretARN" = [secrets.runtime, secrets.migration]
          }
        }
      }] : [])
    })
  }
}

locals {
  peo_crypto_policy = jsonencode({
    Version = "2012-10-17"
    Statement = concat([{
      Effect = "Allow", Action = ["secretsmanager:GetSecretValue"], Resource = [var.peo_crypto_secret_arn]
      }], var.peo_crypto_kms_key_arn == "" ? [] : [{
      Effect = "Allow", Action = ["kms:Decrypt"], Resource = [var.peo_crypto_kms_key_arn]
      Condition = { StringEquals = {
        "kms:ViaService"                  = "secretsmanager.${var.region}.amazonaws.com"
        "kms:EncryptionContext:SecretARN" = var.peo_crypto_secret_arn
      } }
    }])
  })
}

resource "aws_iam_role_policy" "peo_crypto" {
  count  = var.attach_peo_crypto_policy && var.peo_crypto_secret_arn != "" ? 1 : 0
  name   = "mentora-b-peo-crypto-authority"
  role   = element(reverse(split("/", var.task_role_arns.PEO)), 0)
  policy = local.peo_crypto_policy
}

resource "terraform_data" "role_contract" {
  input = var.execution_roles
  lifecycle {
    precondition {
      condition = var.allow_shared_lab_role ? (
        var.lab_environment == "qa" && var.execution_roles.PEO == "LabRole" && var.execution_roles.ACA == "LabRole" &&
        var.task_role_arns.PEO == var.task_role_arns.ACA &&
        can(regex("^arn:aws:iam::[0-9]{12}:role/LabRole$", var.task_role_arns.PEO)) &&
        !var.attach_execution_policies && !var.attach_peo_crypto_policy
      ) : (var.execution_roles.PEO != var.execution_roles.ACA && var.task_role_arns.PEO != var.task_role_arns.ACA)
      error_message = "Use separate service roles or explicitly acknowledge the shared Learner Lab role limitation."
    }
  }
}

resource "aws_iam_role_policy" "execution_secrets" {
  for_each   = var.attach_execution_policies ? var.execution_roles : {}
  name       = "mentora-b-${lower(each.key)}-database-secrets"
  role       = each.value
  policy     = local.policy_documents[each.key]
  depends_on = [terraform_data.role_contract]
}
