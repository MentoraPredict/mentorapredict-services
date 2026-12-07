mock_provider "aws" {
  mock_resource "aws_elasticache_replication_group" {
    defaults = {
      primary_endpoint_address = "valkey.identity.internal"
    }
  }

  mock_resource "aws_secretsmanager_secret" {
    defaults = {
      arn = "arn:aws:secretsmanager:us-east-1:123456789012:secret:identity-valkey"
    }
  }
}

variables {
  name_prefix     = "mp-stg-use1"
  vpc_id          = "vpc-0123456789abcdef0"
  data_subnet_ids = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
}

run "creates_a_private_cache_that_never_evicts" {
  command = apply

  assert {
    condition     = one(aws_elasticache_parameter_group.this.parameter).value == "noeviction"
    error_message = "The cache must never evict keys."
  }

  assert {
    condition     = aws_elasticache_parameter_group.this.family == "valkey8"
    error_message = "The parameter group must match the engine version."
  }

  assert {
    condition     = aws_elasticache_replication_group.this.transit_encryption_enabled
    error_message = "Connections to the cache must be encrypted."
  }

  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.clients) == 0
    error_message = "No client may reach the cache unless it is listed."
  }
}

run "admits_the_listed_clients" {
  command = apply

  variables {
    client_security_group_ids = ["sg-0123456789abcdef0"]
  }

  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.clients) == 1
    error_message = "Each listed client must get its own rule."
  }
}
