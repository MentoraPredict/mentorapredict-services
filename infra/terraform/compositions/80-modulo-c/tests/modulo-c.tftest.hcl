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

  mock_resource "aws_iam_role" {
    defaults = {
      arn = "arn:aws:iam::123456789012:role/mentora-qa"
    }
  }

  mock_resource "aws_iam_policy" {
    defaults = {
      arn = "arn:aws:iam::123456789012:policy/mentora-qa"
    }
  }

  mock_data "aws_iam_policy_document" {
    defaults = {
      json = "{\"Version\":\"2012-10-17\",\"Statement\":[]}"
    }
  }
}


variables {
  region                 = "us-east-1"
  account_id             = "123456789012"
  environment            = "staging"
  owner                  = "plataforma"
  cost_center            = "mpc-395"
  infrastructure_version = "mpc-395-test"
  vpc_id                 = "vpc-0123456789abcdef0"
  data_subnet_ids        = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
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
  kafka_bootstrap_brokers = "internal-mp-stg-kafka-1234567890.us-east-1.elb.amazonaws.com:9092"
  kafka_cluster_arn       = ""
  content_bucket_arns     = ["arn:aws:s3:::test-module-c-content"]
  content_kms_key_arns    = []
  service_overrides = {
    ATT = {
      s3_bucket_arns  = ["arn:aws:s3:::test-attendance-evidence"]
      s3_kms_key_arns = ["arn:aws:kms:us-east-1:123456789012:key/test-attendance"]
    }
  }
}

run "plans_module_c_data" {
  command = apply

  assert {
    condition     = output.rds_port == 5432
    error_message = "The PostgreSQL port must be 5432."
  }

  assert {
    condition     = output.valkey_endpoint == "valkey.modulo-c.internal"
    error_message = "Valkey must expose its primary endpoint."
  }
}

run "derives_replicas_from_level" {
  command = plan

  assert {
    condition     = output.valkey_port == 6379
    error_message = "Valkey must publish its default TLS port even when the provider returns null."
  }
  assert {
    condition     = output.replicas_min["AUL"] == 3
    error_message = "Level 1 services need three replicas."
  }

  assert {
    condition     = output.replicas_min["ANL"] == 2
    error_message = "Level 2 services need two replicas."
  }
}

run "creates_one_role_per_service" {
  command = plan

  assert {
    condition     = length(output.service_role_arns) == 10
    error_message = "Module C must create ten ECS task roles."
  }

  assert {
    condition     = output.service_role_names["CNT"] == "mentora-qa-cnt"
    error_message = "Each service must receive its own ECS task role."
  }
}

run "publishes_topics" {
  command = plan

  assert {
    condition     = length(output.topic_names) == 17
    error_message = "Module C owns the 17 topics in the canonical event contract."
  }
}

run "reuses_existing_role" {
  command = plan

  variables {
    create_service_roles      = false
    existing_service_role_arn = "arn:aws:iam::123456789012:role/LabRole"
  }

  assert {
    condition     = output.service_role_arns["AUL"] == "arn:aws:iam::123456789012:role/LabRole"
    error_message = "Every service must reuse the supplied role when role creation is disabled."
  }
}
