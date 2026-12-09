mock_provider "aws" {}

variables {
  name   = "mp-stg-authorizer"
  vpc_id = "vpc-0123456789abcdef0"
  # Any file serves as package while planning.
  package_path             = "main.tf"
  role_arn                 = "arn:aws:iam::123456789012:role/example"
  secret_arn               = "arn:aws:secretsmanager:us-east-1:123456789012:secret:example"
  subnet_ids               = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
  valkey_security_group_id = "sg-0123456789abcdef0"
  alb_security_group_id    = "sg-0123456789abcdef1"
  trusted_issuers = {
    "https://identity.example.test" = {
      jwks_uri             = "https://identity.example.test/oauth2/jwks"
      audience             = "mentora-api"
      max_lifetime_seconds = 300
    }
  }
}

run "runs_in_the_network_without_secrets_in_the_environment" {
  command = plan
  assert {
    condition     = aws_lambda_function.this.runtime == "java21" && aws_lambda_function.this.timeout == 10 && length(aws_lambda_function.this.vpc_config) == 1
    error_message = "The function must run on Java 21 inside the network."
  }
  assert {
    condition     = toset(keys(aws_lambda_function.this.environment[0].variables)) == toset(["AUTHZ_SECRET_ARN", "AUTHZ_TRUSTED_ISSUERS"])
    error_message = "The environment carries the issuers and the ARN of the secret, never a secret value."
  }
  assert {
    condition     = jsondecode(aws_lambda_function.this.environment[0].variables["AUTHZ_TRUSTED_ISSUERS"])["https://identity.example.test"].maxLifetimeSeconds == 300
    error_message = "The issuers must reach the function in the format it reads."
  }
}

run "reject_long_lived_tokens" {
  command = plan
  variables {
    trusted_issuers = {
      "https://identity.example.test" = {
        jwks_uri             = "https://identity.example.test/oauth2/jwks"
        audience             = "mentora-api"
        max_lifetime_seconds = 3600
      }
    }
  }
  expect_failures = [var.trusted_issuers]
}
