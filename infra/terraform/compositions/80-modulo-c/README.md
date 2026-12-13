# Module C QA data layer

This composition adds only Module C-owned data and configuration on top of the existing Module A QA platform. It never creates or modifies the shared VPC, subnets, ECS cluster, Fargate services, ECR repositories, NLB or Kafka broker. Module C application tasks run on the existing Module A ECS/Fargate cluster; the QA Kafka broker is the shared node supplied by [`62-brokers`](../62-brokers/README.md).

## What it creates

- One shared RDS PostgreSQL 16 instance for QA with a separate database per Module C service. Production uses one instance per service; QA keeps one instance to control cost.
- One ElastiCache Valkey replication group for AUL and CNT. Its security group accepts traffic only from those two Fargate task security groups; other C services have no network ingress to Valkey.
- One KMS key for the shared data resources and one KMS key per service.
- One Secrets Manager secret for the runtime database role and one for the migration role of each service, plus one secret for the Valkey auth token.
- The single ECS task role and least-privilege IAM policy for each service. The role trust is restricted to ECS tasks in the account and region. With `create_service_roles = false`, each service reuses `existing_service_role_arn`; this is only a Learner Lab fallback and does not provide per-service IAM isolation. `83-modulo-c-ecs` consumes the ARNs from this layer instead of creating a second role.
- SSM Parameter Store entries for the PostgreSQL, Valkey and Kafka endpoints, and for each service role, secret, database, topic list, level and `replicas_min`.
- The Module C Kafka topic catalogue. Topics are created by the `82-modulo-c-topics` composition.

The service catalogue lives in `../../modules/modulo-c-catalog` and is the single source of truth for names, levels, databases, topics and cache usage.

## Prerequisites

The composition consumes outputs from Module A. Fill `qa.tfvars` with:

| Input | Module A source |
| --- | --- |
| `vpc_id` | Network composition output `vpc_id` |
| `data_subnet_ids` | Network composition output `subnet_ids_by_tier["datos"]` |
| `postgres_client_security_group_ids` | All ten existing Fargate task security groups from `60-platform` output `task_security_group_ids` |
| `valkey_client_security_group_ids` | Only the AUL and CNT task security groups from the same `60-platform` output |
| `kafka_bootstrap_brokers` | `62-brokers` output `kafka_bootstrap_servers` (plaintext NLB on port 9092) |
| `kafka_cluster_arn` | Empty in QA, where the shared QA broker is plaintext; in production, the approved broker cluster ARN used to scope IAM grants |
| `create_service_roles` | `false` in the Learner Lab, which only provides `LabRole`; `true` in production |
| `existing_service_role_arn` | `LabRole` ARN when `create_service_roles` is `false` |
| `content_bucket_arns` | S3 buckets used by CNT, ASG, ANL and RPT |
| `content_kms_key_arns` | KMS keys used by those buckets |
| `additional_kafka_read_topics` | Upstream Module A/B topics consumed by a service, keyed by service code |
| `service_overrides` | Consumer-group prefix per service plus documented exceptions such as the ATT evidence bucket |

`account_id` is required so IAM policies can be built without calling STS during plan.

The ECS cluster and Fargate services are owned by Module A's `60-platform`; use their existing task security groups as the database/cache clients. The QA Kafka node is delivered by `62-brokers` (MPC-535); its `kafka_bootstrap_servers` output includes the internal NLB address and port 9092. On an account that can create IAM roles, leave `create_service_roles = true`; in the Learner Lab set it to `false` and provide the `LabRole` ARN.

## Apply order

Run the layers in this order:

1. `80-modulo-c`: KMS keys, RDS, Valkey, secrets, ECS task roles, SSM parameters.
2. `81-modulo-c-databases`: databases, runtime roles, migration roles, grants and the `pgcrypto` extension.
3. `82-modulo-c-topics`: Module C topics on the QA Kafka node from `62-brokers`.
4. `83-modulo-c-ecs`: reads `service_role_arns` from this layer's remote state and attaches each ARN to its task definition. Layer 83 never creates a task role. It owns the ECS/Fargate task definitions and services; Module C does not create another cluster or duplicate services.

Layer 81 must run where it can reach the private RDS endpoint (a CI runner inside the VPC, a bastion with Session Manager port forwarding, or an ECS one-off task). Layer 82 must reach the internal NLB of `62-brokers`; QA has no Kafka authentication or TLS yet, so the broker cannot enforce per-service ACLs.

```bash
terraform -chdir=infra/terraform/compositions/80-modulo-c init -backend-config=backend.hcl
terraform -chdir=infra/terraform/compositions/80-modulo-c plan -var-file=qa.tfvars -out=80-modulo-c.tfplan
terraform -chdir=infra/terraform/compositions/80-modulo-c apply 80-modulo-c.tfplan

terraform -chdir=infra/terraform/compositions/81-modulo-c-databases init -backend-config=backend.hcl
terraform -chdir=infra/terraform/compositions/81-modulo-c-databases plan -var-file=qa.tfvars -out=81-modulo-c-databases.tfplan
terraform -chdir=infra/terraform/compositions/81-modulo-c-databases apply 81-modulo-c-databases.tfplan

terraform -chdir=infra/terraform/compositions/82-modulo-c-topics init -backend-config=backend.hcl
terraform -chdir=infra/terraform/compositions/82-modulo-c-topics plan -var-file=qa.tfvars -out=82-modulo-c-topics.tfplan
terraform -chdir=infra/terraform/compositions/82-modulo-c-topics apply 82-modulo-c-topics.tfplan
```

The PowerShell helper runs the three layers in order and writes each `terraform output -json` to `infra/terraform/artifacts/`:

```powershell
pwsh infra/terraform/scripts/apply-modulo-c.ps1 -Action plan
pwsh infra/terraform/scripts/apply-modulo-c.ps1 -Action apply
```

Outputs are also stored in the S3 state of each layer. The SSM parameters are the runtime contract for the existing ECS/Fargate tasks and application configuration.

## Validation without AWS credentials

The tests use mocked providers, so they do not need an AWS account:

```bash
terraform -chdir=infra/terraform/modules/modulo-c-catalog test
terraform -chdir=infra/terraform/modules/modulo-c-data test
terraform -chdir=infra/terraform/modules/modulo-c-service test
terraform -chdir=infra/terraform/modules/modulo-c-databases test
terraform -chdir=infra/terraform/modules/modulo-c-topics test
terraform -chdir=infra/terraform/compositions/80-modulo-c test
```

`terraform validate` must also pass in every module and composition.

## Security model

- No password is written in Terraform, in a variable or in the repository. The RDS master password is managed by RDS (`manage_master_user_password`), and every service password is generated by `random_password` and stored in Secrets Manager encrypted with the service KMS key.
- Fargate tasks do not receive static AWS keys. Each task uses its ECS task role to read its own secrets and parameters and decrypt its KMS keys. In the Learner Lab, where roles cannot be created, tasks reuse `LabRole`; this is acceptable only for QA with synthetic data and does not isolate services at the IAM layer.
- The runtime database role does not own its database. Migrations run with the owner role, and the runtime role receives `SELECT`, `INSERT`, `UPDATE` and `DELETE` through default privileges. Migrations enable row-level security on tables with minors' data; because the migration role owns those tables, it keeps full access without the `BYPASSRLS` attribute, which the RDS master user cannot grant. Do not use `FORCE ROW LEVEL SECURITY` unless the owner must also be constrained; see `DOC-C-ARQ-10`.
- PostgreSQL requires TLS (`rds.force_ssl = 1`) and Valkey uses in-transit and at-rest encryption. QA Kafka is plaintext without authentication until Module A completes the broker security work. The exact topic access lists are published separately, but no Kafka ACL is effective on the current broker.
- Secret rotation is enabled when the platform supplies a rotation Lambda in `rotation_lambda_arn`. The Lambda must rotate both the runtime and migration secrets.

## Tags

The shared tags module adds `modulo`, `servicio` and `entorno` to every resource. Shared data resources use `servicio = "compartido"`; each service resource uses its three-letter code. Per-service resources also carry the code through the `servicio` tag.

## Monthly additional cost in QA

List prices for `us-east-1`, on demand, rounded. Module A costs (ECS, brokers, NAT, ECR) are excluded because this composition does not create them.

| Item | Configuration | USD/month |
| --- | --- | ---: |
| RDS PostgreSQL `db.t4g.medium` | 1 instance, single-AZ, 730 h at 0.068 USD/h | 49.64 |
| RDS gp3 storage | 100 GiB at 0.115 USD/GiB-month | 11.50 |
| RDS backups | 7 days, within the free backup allowance | 0.00 |
| ElastiCache Valkey `cache.t4g.micro` | 1 node, 730 h at 0.016 USD/h | 11.68 |
| KMS | 11 customer-managed keys at 1 USD/key-month | 11.00 |
| KMS requests | Small QA volume | 1.00 |
| Secrets Manager | 21 secrets at 0.40 USD/secret-month | 8.40 |
| Secrets Manager requests | Small QA volume | 1.00 |
| CloudWatch Logs | PostgreSQL logs, about 2 GiB | 1.00 |
| SSM Parameter Store | Standard parameters | 0.00 |
| Kafka topics | No additional broker capacity | 0.00 |
| **Estimated total** | | **95.22** |
| **Budget with 10 % buffer** | | **105.00** |

Multi-AZ RDS roughly doubles the RDS line to about 123 USD/month. Two Valkey nodes add about 12 USD/month. A production layout with one RDS instance per service starts at about 650 USD/month before the shared ECS platform and broker costs.

## Limitations

- The Learner Lab cannot create IAM roles, so this layer reuses `LabRole` there. On a full account, keep `create_service_roles = true`.
- The database layer cannot run from a laptop outside the VPC. Use a runner inside the VPC or a Session Manager port-forward.
- QA Kafka is plaintext and has no client ACL enforcement. Do not use real data, and enable TLS plus authenticated per-service ACLs before production.
- Row-level security policies are applied by the service migrations, not by Terraform. Terraform creates the roles, grants and default privileges that make those policies effective.


## Kafka topic access

The per-service SSM parameters expose `produced_topics` and direct `consumed_topics` separately. The analytics-only exception for `mp.aul.actividad.v1` is exposed as `lake_ingestion_topics` for ANL; RSK remains the only direct consumer. The current QA Kafka broker has no authentication or ACL enforcement, so these values describe the intended access contract but do not enforce it.
