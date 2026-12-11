mock_provider "aws" {
  mock_resource "aws_kms_key" {
    defaults = {
      arn = "arn:aws:kms:us-east-1:123456789012:key/modulo-c-aul"
    }
  }

  mock_resource "aws_secretsmanager_secret" {
    defaults = {
      arn = "arn:aws:secretsmanager:us-east-1:123456789012:secret:mentora-qa-aul-db"
    }
  }

  mock_resource "aws_iam_role" {
    defaults = {
      arn = "arn:aws:iam::123456789012:role/mentora-qa-aul"
    }
  }

  mock_resource "aws_iam_policy" {
    defaults = {
      arn = "arn:aws:iam::123456789012:policy/mentora-qa-aul"
    }
  }

  mock_data "aws_iam_policy_document" {
    defaults = {
      json = "{\"Version\":\"2012-10-17\",\"Statement\":[]}"
    }
  }
}


variables {
  name_prefix             = "mp-stg-use1"
  environment             = "staging"
  region                  = "us-east-1"
  account_id              = "123456789012"
  service                 = "AUL"
  service_name            = "classroom-service"
  level                   = 1
  database_name           = "aula_db"
  topics                  = ["mp.aul.aula.v1", "mp.aul.unidad.v1", "mp.peo.persona.v1"]
  produced_topics         = ["mp.aul.aula.v1", "mp.aul.unidad.v1"]
  consumed_topics         = ["mp.peo.persona.v1"]
  valkey_enabled          = true
  db_host                 = "postgres.modulo-c.internal"
  db_port                 = 5432
  valkey_endpoint         = "valkey.modulo-c.internal"
  valkey_secret_arn       = "arn:aws:secretsmanager:us-east-1:123456789012:secret:valkey"
  kafka_bootstrap_brokers = "internal-mp-stg-kafka-1234567890.us-east-1.elb.amazonaws.com:9092"
  kafka_cluster_arn       = ""
  data_kms_key_arn        = "arn:aws:kms:us-east-1:123456789012:key/modulo-c-data"
  ssm_prefix              = "/mentora/staging/modulo-c"
  tags = {
    proyecto = "mentorapredict"
    entorno  = "staging"
    modulo   = "c"
  }
}

run "plans_service_role" {
  command = plan

  assert {
    condition     = output.replicas_min == 3
    error_message = "A level 1 service needs three minimum replicas."
  }

  assert {
    condition     = tolist(output.produced_topics) == tolist(["mp.aul.aula.v1", "mp.aul.unidad.v1"])
    error_message = "The task role catalogue must expose the exact produced topics."
  }

  assert {
    condition     = tolist(output.consumed_topics) == tolist(["mp.peo.persona.v1"])
    error_message = "The task role catalogue must expose the exact consumed topics."
  }

  assert {
    condition     = length(output.lake_ingestion_topics) == 0
    error_message = "AUL must not receive analytics lake-ingestion topics."
  }
}

run "plans_msk_policy_without_wildcards" {
  command = plan

  variables {
    kafka_cluster_arn           = "arn:aws:kafka:us-east-1:123456789012:cluster/mp-qa/11111111-1111-1111-1111-111111111111"
    kafka_consumer_group_prefix = "modulo-c.classroom-service.consumidor."
    additional_kafka_read_topics = [
      "mp.peo.persona.v1"
    ]
  }

  assert {
    condition     = length(output.produced_topics) == 2
    error_message = "Adding MSK grants must not change the produced-topic contract."
  }
}

run "reuses_existing_role" {
  command = plan

  variables {
    create_iam_role   = false
    existing_role_arn = "arn:aws:iam::123456789012:role/LabRole"
  }

  assert {
    condition     = output.role_arn == "arn:aws:iam::123456789012:role/LabRole"
    error_message = "The service must reuse the supplied role when role creation is disabled."
  }
}
