# Module C ECS runtime — QA and production

This reusable C-only composition consumes the shared ECS cluster, execution role, VPC, private subnets, broker and endpoint outputs. It never creates or replaces those shared resources.

## Apply order

1. Apply the shared platform/network composition for the selected environment.
2. Apply 80-modulo-c with the QA state or isolated production state.
3. Apply 81-modulo-c-databases using the matching 80 state.
4. Apply 82-modulo-c-topics against the matching Kafka endpoint.
5. Apply this composition with the matching environment tfvars and a separate backend key.

The assistant cannot apply AWS resources without the account credentials and approved platform outputs. Review a Terraform plan before any apply.

## Ownership

C creates task definitions/services, ECS task roles and policies, task security groups, a C-owned Service Connect namespace, log groups, CPU/memory scaling policies and minimum-running-task alarms.

A/platform owns the ECS cluster, task execution role, VPC/subnets, ALB/listeners/target groups, ECR repositories, Kafka broker, private endpoints and shared observability. Existing target groups are attached only when explicitly supplied. No second VPC, cluster, ALB, broker or ECR is created.

Tasks run in private subnets with no public IP. Task roles are separate from the shared execution role. The execution role must be allowed to pull images, write logs, retrieve each C runtime secret and decrypt its KMS key. Runtime roles do not receive migration-owner secrets. Internal service-to-service access is denied unless listed in service_dependencies.

## QA

The QA example enables AUL and ATT because their Dockerfiles are included in MPC-677 and MPC-678. The other eight services remain disabled until their images/task-definition inputs from MPC-646 are available. QA uses two private AZ subnets, one minimum task per service, lower CPU/memory and the single-broker plaintext Kafka listener.

## Production

The production example configures all ten catalogue services, three private AZ subnets, three minimum tasks per service, larger CPU/memory profiles, bounded DB pools, CPU/memory autoscaling, TLS/IAM Kafka, and 90-day log retention. The Fargate and RDS values are initial load-test hypotheses, not approved capacity guarantees. DOC-INF-03 and DOC-INF-04 do not define per-service capacity for an individual institution. Replace CPU/memory, task counts, pool limits and database sizing using institution-specific measurements before production apply. The global load design figures are not per-institution sizing.

The production data composition must use Multi-AZ RDS, 35-day PITR, Valkey replicas and a monthly backup copy retained for 12 months. This composition does not create a second region or claim region-loss RTO/RPO compliance. The previous multi-region design is not automatically in MVP scope.

## Shared platform contract required before plan/apply

- Shared ECS cluster name and task execution role ARN.
- VPC ID and two QA / three production private application subnets.
- Broker security group and, in production, MSK TLS/IAM bootstrap servers and cluster ARN.
- S3 gateway endpoint prefix list for S3-enabled services.
- Interface endpoint security groups.
- Existing ALB security group and approved target-group ARN for public routes (AUL only unless architecture approves another route).
- Data state bucket/key and actual ECR image URIs for every enabled service.
- Execution-role permission to retrieve the C runtime secrets and decrypt their KMS keys.

## Validation

Run terraform fmt, init, validate, test, TFLint and Checkov. Then plan against real state outputs and verify that no shared A resource is created, replaced or destroyed. No production apply is included in this PR.
