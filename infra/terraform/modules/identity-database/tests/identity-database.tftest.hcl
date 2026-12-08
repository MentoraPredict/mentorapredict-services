mock_provider "aws" {}

variables {
  name_prefix     = "mp-stg"
  vpc_id          = "vpc-0123456789abcdef0"
  data_subnet_ids = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
}

run "private_and_encrypted" {
  command = plan
  assert {
    condition     = !aws_db_instance.this.publicly_accessible && aws_db_instance.this.storage_encrypted && aws_db_instance.this.manage_master_user_password
    error_message = "The database must be private, encrypted and keep its password in Secrets Manager."
  }
  assert {
    condition     = aws_db_instance.this.db_name == "identity" && aws_db_instance.this.engine == "postgres"
    error_message = "identity-service uses a PostgreSQL database named identity."
  }
}

run "reject_a_single_zone" {
  command = plan
  variables {
    data_subnet_ids = ["subnet-0123456789abcdef0"]
  }
  expect_failures = [var.data_subnet_ids]
}
