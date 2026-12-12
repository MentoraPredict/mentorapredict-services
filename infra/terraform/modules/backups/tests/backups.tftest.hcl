mock_provider "aws" {}
mock_provider "aws" {
  alias = "copy"
  mock_resource "aws_kms_key" {
    defaults = { arn = "arn:aws:kms:us-west-2:123456789012:key/0123" }
  }
  mock_resource "aws_backup_vault" {
    defaults = { arn = "arn:aws:backup:us-west-2:123456789012:backup-vault:mp-prod-usw2-recovery" }
  }
}

variables {
  name          = "mp-prod-use1-backups"
  role_arn      = "arn:aws:iam::123456789012:role/LabRole"
  database_arns = ["arn:aws:rds:us-east-1:123456789012:cluster:mp-prod-use1-idn-db"]
}

run "every_backup_is_copied_to_the_other_region" {
  command = apply
  variables {
    copy_vault_name = "mp-prod-usw2-recovery"
  }
  assert {
    condition     = one(one(aws_backup_plan.this.rule).copy_action).destination_vault_arn == aws_backup_vault.copy["copy"].arn
    error_message = "The copy must go to the vault of the other region."
  }
  assert {
    condition     = aws_backup_vault.copy["copy"].kms_key_arn == aws_kms_key.copy["copy"].arn
    error_message = "The copies need a key of the account, or they cannot be restored through RDS."
  }
  assert {
    condition     = one(aws_backup_plan.this.rule).schedule == "cron(0 5,17 * * ? *)" && one(one(aws_backup_plan.this.rule).lifecycle).delete_after == 14
    error_message = "Backups run twice a day and are kept two weeks."
  }
}

run "without_a_copy_region" {
  command = apply
  assert {
    condition     = length(aws_backup_vault.copy) == 0 && length(one(aws_backup_plan.this.rule).copy_action) == 0 && output.copy_vault_name == null
    error_message = "Without a copy vault nothing leaves the region."
  }
}

run "reject_something_that_is_not_a_database" {
  command = plan
  variables {
    database_arns = ["mp-prod-use1-idn-db"]
  }
  expect_failures = [var.database_arns]
}
