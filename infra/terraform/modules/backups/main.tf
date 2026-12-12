locals {
  copies = var.copy_vault_name == null ? {} : { copy = var.copy_vault_name }
}

resource "aws_backup_vault" "this" {
  name = var.name
}

# A key of the account, not of AWS Backup: restoring through RDS has to be able to use it.
resource "aws_kms_key" "copy" {
  for_each                = local.copies
  provider                = aws.copy
  description             = "Copies of the database backups"
  enable_key_rotation     = true
  deletion_window_in_days = 30
}

resource "aws_backup_vault" "copy" {
  for_each    = local.copies
  provider    = aws.copy
  name        = each.value
  kms_key_arn = aws_kms_key.copy[each.key].arn
}

resource "aws_backup_plan" "this" {
  name = var.name

  rule {
    rule_name         = "databases"
    target_vault_name = aws_backup_vault.this.name
    schedule          = var.schedule
    start_window      = 60
    completion_window = 180

    lifecycle {
      delete_after = var.retention_days
    }

    dynamic "copy_action" {
      for_each = local.copies
      content {
        destination_vault_arn = aws_backup_vault.copy[copy_action.key].arn
        lifecycle {
          delete_after = var.retention_days
        }
      }
    }
  }
}

resource "aws_backup_selection" "databases" {
  name         = "${var.name}-databases"
  plan_id      = aws_backup_plan.this.id
  iam_role_arn = var.role_arn
  resources    = var.database_arns
}
