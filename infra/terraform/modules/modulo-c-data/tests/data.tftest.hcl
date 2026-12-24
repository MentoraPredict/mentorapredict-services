mock_provider "aws" {
  mock_resource "aws_db_instance" {
    defaults = {
      address = "postgres.modulo-c.internal"
      port    = 5432
      master_user_secret = [
        {
          secret_arn = "arn:aws:secretsmanager:us-east-1:123456789012:secret:rds-master"
        }
      ]
    }
  }

  mock_resource "aws_elasticache_replication_group" {
    defaults = {
      primary_endpoint_address = "valkey.modulo-c.internal"
      # The real provider leaves port null when it is not configured explicitly.
      port = null
    }
  }

  mock_resource "aws_kms_key" {
    defaults = {
      arn = "arn:aws:kms:us-east-1:123456789012:key/modulo-c"
    }
  }

  mock_resource "aws_secretsmanager_secret" {
    defaults = {
      arn = "arn:aws:secretsmanager:us-east-1:123456789012:secret:modulo-c"
    }
  }
}


variables {
  name_prefix     = "mp-stg-use1"
  vpc_id          = "vpc-0123456789abcdef0"
  data_subnet_ids = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
  postgres_client_security_group_ids = [
    "sg-0123456789abcdef0",
    "sg-0123456789abcdef1",
    "sg-0123456789abcdef2",
    "sg-0123456789abcdef3",
    "sg-0123456789abcdef4",
    "sg-0123456789abcdef5",
    "sg-0123456789abcdef6",
    "sg-0123456789abcdef7",
    "sg-0123456789abcdef8",
    "sg-0123456789abcdef9"
  ]
  valkey_client_security_group_ids = [
    "sg-0123456789abcdef0",
    "sg-0123456789abcdef1"
  ]
  tags = {
    proyecto = "mentorapredict"
    entorno  = "staging"
    modulo   = "c"
  }
}

run "creates_shared_data" {
  command = apply

  assert {
    condition     = output.rds_port == 5432
    error_message = "The shared PostgreSQL instance must expose port 5432."
  }

  assert {
    condition     = output.valkey_endpoint == "valkey.modulo-c.internal"
    error_message = "The Valkey cache must expose its primary endpoint."
  }

  assert {
    condition     = output.valkey_port == 6379
    error_message = "The Valkey cache port must default to 6379 when the provider returns null."
  }

  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.postgres) == 10
    error_message = "All ten Module C task security groups may reach the isolated PostgreSQL instance."
  }

  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.valkey) == 2
    error_message = "Only AUL and CNT task security groups may reach Valkey."
  }
}
