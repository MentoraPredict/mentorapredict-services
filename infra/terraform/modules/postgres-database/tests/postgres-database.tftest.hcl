mock_provider "aws" {}

variables {
  name_prefix     = "mp-stg"
  name_suffix     = "idn-db"
  database_name   = "idn"
  admin_username  = "identity_admin"
  vpc_id          = "vpc-0123456789abcdef0"
  data_subnet_ids = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
}

run "private_and_encrypted" {
  command = plan
  assert {
    condition     = !aws_db_instance.this[0].publicly_accessible && aws_db_instance.this[0].storage_encrypted && aws_db_instance.this[0].manage_master_user_password
    error_message = "The database must be private, encrypted and keep its password in Secrets Manager."
  }
  assert {
    condition     = aws_db_instance.this[0].identifier == "mp-stg-idn-db" && aws_db_instance.this[0].db_name == "idn" && aws_db_instance.this[0].engine == "postgres"
    error_message = "Each database takes its own name."
  }
}

run "reject_a_single_zone" {
  command = plan
  variables {
    data_subnet_ids = ["subnet-0123456789abcdef0"]
  }
  expect_failures = [var.data_subnet_ids]
}

run "aurora_for_production" {
  command = plan
  variables {
    engine = "aurora"
  }
  assert {
    condition     = length(aws_db_instance.this) == 0 && length(aws_rds_cluster_instance.this) == 2
    error_message = "Production runs an Aurora cluster with a writer and a reader."
  }
  assert {
    condition     = aws_rds_cluster.this[0].deletion_protection && !aws_rds_cluster.this[0].skip_final_snapshot && aws_rds_cluster.this[0].storage_encrypted && aws_rds_cluster.this[0].backup_retention_period >= 7
    error_message = "The data of production is encrypted, backed up and protected from deletion."
  }
}

run "restored_from_a_backup" {
  command = plan
  variables {
    engine              = "aurora"
    snapshot_identifier = "arn:aws:rds:us-west-2:123456789012:cluster-snapshot:awsbackup:copyjob-1"
  }
  assert {
    condition     = aws_rds_cluster.this[0].snapshot_identifier == var.snapshot_identifier && aws_rds_cluster.this[0].manage_master_user_password && aws_rds_cluster.this[0].deletion_protection
    error_message = "A restored database is protected like a new one."
  }
}
