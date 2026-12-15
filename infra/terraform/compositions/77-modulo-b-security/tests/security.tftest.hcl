mock_provider "aws" {}

variables {
  region = "us-east-1"
  secret_arns = {
    PEO = { runtime = "arn:aws:secretsmanager:us-east-1:123456789012:secret:peo-runtime", migration = "arn:aws:secretsmanager:us-east-1:123456789012:secret:peo-migration" }
    ACA = { runtime = "arn:aws:secretsmanager:us-east-1:123456789012:secret:aca-runtime", migration = "arn:aws:secretsmanager:us-east-1:123456789012:secret:aca-migration" }
  }
  execution_roles = { PEO = "peo-execution", ACA = "aca-execution" }
  task_role_arns  = { PEO = "arn:aws:iam::123456789012:role/peo-task", ACA = "arn:aws:iam::123456789012:role/aca-task" }
  kms_key_arns    = { PEO = "arn:aws:kms:us-east-1:123456789012:key/test-key" }
}
run "scoped_secret_references" {
  command = plan
  assert {
    condition     = output.service_configuration.PEO.secrets.DB_PASSWORD == "${var.secret_arns.PEO.runtime}:password::" && output.service_configuration.ACA.environment.DB_MIGRATION_USER == "aca_migrator"
    error_message = "ECS references must select the correct secret and database role."
  }
  assert {
    condition     = toset(jsondecode(output.execution_secret_policies.PEO).Statement[0].Resource) == toset([var.secret_arns.PEO.runtime, var.secret_arns.PEO.migration]) && !contains(jsondecode(output.execution_secret_policies.PEO).Statement[0].Resource, var.secret_arns.ACA.runtime)
    error_message = "PEO execution must only receive PEO secret permissions."
  }
  assert {
    condition     = jsondecode(output.execution_secret_policies.PEO).Statement[1].Condition.StringEquals["kms:ViaService"] == "secretsmanager.us-east-1.amazonaws.com" && length(jsondecode(output.execution_secret_policies.ACA).Statement) == 1
    error_message = "Customer-key decrypt must be limited to Secrets Manager; AWS-managed keys add no KMS grant."
  }
  assert {
    condition     = length(aws_iam_role_policy.execution_secrets) == 0 && output.service_iam_isolation
    error_message = "IAM attachment must be disabled by default."
  }
}
run "shared_role_requires_acknowledgement" {
  command = plan
  variables {
    execution_roles = { PEO = "LabRole", ACA = "LabRole" }
  }
  expect_failures = [terraform_data.role_contract]
}
run "shared_lab_role_is_not_isolated" {
  command = plan
  variables {
    execution_roles       = { PEO = "LabRole", ACA = "LabRole" }
    task_role_arns        = { PEO = "arn:aws:iam::123456789012:role/LabRole", ACA = "arn:aws:iam::123456789012:role/LabRole" }
    allow_shared_lab_role = true
    lab_environment       = "qa"
  }
  assert {
    condition     = !output.service_iam_isolation
    error_message = "A shared execution role cannot isolate the services."
  }
}

run "shared_lab_role_rejected_for_production" {
  command = plan
  variables {
    execution_roles       = { PEO = "LabRole", ACA = "LabRole" }
    task_role_arns        = { PEO = "arn:aws:iam::123456789012:role/LabRole", ACA = "arn:aws:iam::123456789012:role/LabRole" }
    allow_shared_lab_role = true
    lab_environment       = "prod"
  }
  expect_failures = [terraform_data.role_contract]
}

run "explicit_policy_attachment" {
  command = plan
  variables {
    attach_execution_policies = true
  }
  assert {
    condition     = length(aws_iam_role_policy.execution_secrets) == 2 && aws_iam_role_policy.execution_secrets["PEO"].role == "peo-execution"
    error_message = "Opt-in must attach one scoped execution policy per service."
  }
}

run "peo_crypto_is_scoped_and_opt_in" {
  command = plan
  variables {
    peo_crypto_secret_arn  = "arn:aws:secretsmanager:us-east-1:123456789012:secret:peo-crypto"
    peo_crypto_kms_key_arn = "arn:aws:kms:us-east-1:123456789012:key/crypto-key"
  }
  assert {
    condition = (output.service_configuration.PEO.environment.PEO_CRYPTO_AWS_ENABLED == "true" &&
      output.service_configuration.PEO.environment.PEO_CRYPTO_AWS_SECRET_ARN == var.peo_crypto_secret_arn &&
    !contains(keys(output.service_configuration.ACA.environment), "PEO_CRYPTO_AWS_ENABLED"))
    error_message = "Only PEO receives its authority reference."
  }
  assert {
    condition = (length(aws_iam_role_policy.peo_crypto) == 0 &&
      toset(jsondecode(output.peo_crypto_policy).Statement[0].Resource) == toset([var.peo_crypto_secret_arn]) &&
    jsondecode(output.peo_crypto_policy).Statement[1].Condition.StringEquals["kms:EncryptionContext:SecretARN"] == var.peo_crypto_secret_arn)
    error_message = "Task permissions are scoped and unattached by default."
  }
}

run "peo_crypto_attach_is_explicit" {
  command = plan
  variables {
    peo_crypto_secret_arn    = "arn:aws:secretsmanager:us-east-1:123456789012:secret:peo-crypto"
    attach_peo_crypto_policy = true
  }
  assert {
    condition     = length(aws_iam_role_policy.peo_crypto) == 1 && aws_iam_role_policy.peo_crypto[0].role == "peo-task"
    error_message = "The policy must attach only to the PEO task role when requested."
  }
}
