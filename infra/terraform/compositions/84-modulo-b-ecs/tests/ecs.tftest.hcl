mock_provider "aws" {}
variables {
  region                                 = "us-east-1"
  name_prefix                            = "test-b"
  cluster_arn                            = "arn:aws:ecs:us-east-1:123456789012:cluster/shared"
  vpc_id                                 = "vpc-0123456789abcdef0"
  vpc_cidr_block                         = "10.0.0.0/16"
  private_subnet_ids                     = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
  database_host                          = "db.example.invalid"
  database_ca_path                       = "/app/rds-ca.pem"
  database_security_group_id             = "sg-0123456789abcdef0"
  alb_listener_arn                       = "arn:aws:elasticloadbalancing:us-east-1:123456789012:listener/app/test/1234567890123456/1234567890123456"
  alb_security_group_id                  = "sg-0123456789abcdef1"
  oidc_issuer_uri                        = "https://identity.example.invalid"
  oidc_jwk_set_uri                       = "https://identity.example.invalid/oauth2/jwks"
  oidc_audience                          = "mentora-api"
  https_egress_cidr                      = "10.0.0.0/16"
  authorization_valkey_secret_arn        = "arn:aws:secretsmanager:us-east-1:123456789012:secret:valkey-abc123"
  authorization_valkey_security_group_id = "sg-0123456789abcdef2"
  image_uris = {
    PEO = "123456789012.dkr.ecr.us-east-1.amazonaws.com/people-service@sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    ACA = "123456789012.dkr.ecr.us-east-1.amazonaws.com/academic-service@sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
  }
  execution_role_arns = { PEO = "arn:aws:iam::123456789012:role/peo-execution", ACA = "arn:aws:iam::123456789012:role/aca-execution" }
  service_configuration = {
    PEO = {
      name          = "people-service"
      task_role_arn = "arn:aws:iam::123456789012:role/peo-task"
      environment   = { DB_USER = "peo_app", DB_MIGRATION_USER = "peo_migrator" }
      secrets       = { DB_PASSWORD = "arn:aws:secretsmanager:us-east-1:123456789012:secret:peo-runtime:password::", DB_MIGRATION_PASSWORD = "arn:aws:secretsmanager:us-east-1:123456789012:secret:peo-migration:password::" }
    }
    ACA = {
      name          = "academic-service"
      task_role_arn = "arn:aws:iam::123456789012:role/aca-task"
      environment   = { DB_USER = "aca_app", DB_MIGRATION_USER = "aca_migrator" }
      secrets       = { DB_PASSWORD = "arn:aws:secretsmanager:us-east-1:123456789012:secret:aca-runtime:password::", DB_MIGRATION_PASSWORD = "arn:aws:secretsmanager:us-east-1:123456789012:secret:aca-migration:password::" }
    }
  }
}
run "plans_only_b_tasks" {
  command = plan
  assert {
    condition     = toset(keys(aws_ecs_service.service)) == toset(["PEO", "ACA"]) && length(aws_lb_listener_rule.peo.condition) == 1
    error_message = "Only PEO and ACA services and the PEO listener rule are planned."
  }
  assert {
    condition     = aws_lb_listener_rule.peo.priority < 10 && aws_lb_target_group.peo.health_check[0].path == "/actuator/health/readiness"
    error_message = "PEO must precede the shared /v1 catch-all and use readiness."
  }
  assert {
    condition     = alltrue([for service in values(local.services) : service.environment.PEO_EVENTS_RELAY_ENABLED == "false" if service.name == "people-service"]) && local.services.ACA.environment.ACA_EVENTS_RELAY_ENABLED == "false" && local.services.ACA.environment.ACA_GRPC_ENABLED == "false"
    error_message = "Kafka relays and ACA gRPC remain disabled."
  }
  assert {
    condition     = alltrue([for service in values(local.services) : strcontains(service.environment.DB_URL, "sslmode=verify-full")]) && aws_vpc_security_group_ingress_rule.peo.from_port == 8080
    error_message = "Database connections require verified TLS and only PEO receives ALB ingress."
  }
}
run "reject_http_jwks" {
  command = plan
  variables { oidc_jwk_set_uri = "http://identity.example.invalid/jwks" }
  expect_failures = [var.oidc_jwk_set_uri]
}

run "peo_accepts_external_crypto_authority" {
  command = plan
  variables {
    service_configuration = {
      PEO = {
        name          = "people-service"
        task_role_arn = "arn:aws:iam::123456789012:role/peo-task"
        environment   = { DB_USER = "peo_app", DB_MIGRATION_USER = "peo_migrator", PEO_CRYPTO_AWS_ENABLED = "true", PEO_CRYPTO_AWS_SECRET_ARN = "arn:aws:secretsmanager:us-east-1:123456789012:secret:peo-crypto" }
        secrets       = { DB_PASSWORD = "arn:aws:secretsmanager:us-east-1:123456789012:secret:peo-runtime:password::", DB_MIGRATION_PASSWORD = "arn:aws:secretsmanager:us-east-1:123456789012:secret:peo-migration:password::" }
      }
      ACA = {
        name          = "academic-service"
        task_role_arn = "arn:aws:iam::123456789012:role/aca-task"
        environment   = { DB_USER = "aca_app", DB_MIGRATION_USER = "aca_migrator" }
        secrets       = { DB_PASSWORD = "arn:aws:secretsmanager:us-east-1:123456789012:secret:aca-runtime:password::", DB_MIGRATION_PASSWORD = "arn:aws:secretsmanager:us-east-1:123456789012:secret:aca-migration:password::" }
      }
    }
  }
  assert {
    condition     = local.services.PEO.environment.PEO_CRYPTO_AWS_ENABLED == "true"
    error_message = "PEO must receive the authority configuration."
  }
}
