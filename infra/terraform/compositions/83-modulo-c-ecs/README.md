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

C creates task definitions/services, ECS task roles and scoped policies, task security groups, a C-owned Service Connect namespace, log groups, CPU/memory scaling policies and minimum-running-task alarms.

A/platform owns the ECS cluster, task execution role, VPC/subnets, ALB/listeners/target groups, ECR repositories, Kafka broker, private endpoints and shared observability. Existing target groups are attached only when explicitly supplied. No second VPC, cluster, ALB, broker or ECR is created.

Tasks run in private subnets with no public IP. Task security groups allow only VPC DNS, declared database/cache/broker/endpoint/S3 destinations, the shared ALB where attached, and explicitly declared service-to-service calls. The shared execution role must retrieve C runtime and migration secrets and decrypt their KMS keys. Current service application.yml files require DB_MIGRATION_USER/DB_MIGRATION_PASSWORD for Flyway at startup, so this composition temporarily grants each task access only to its own migration secret. Move Flyway to a separate one-off migration task before removing that exception.

## QA

The QA example enables AUL and ATT because their Dockerfiles are included in MPC-677 and MPC-678. The other eight services remain disabled until their images/task-definition inputs from MPC-646 are available. QA uses two private AZ subnets, one minimum task per service, lower CPU/memory and the single-broker plaintext Kafka listener. The attendance evidence bucket and its KMS key must already exist or be provisioned by the approved owner.

## Production

The production example configures all ten catalogue services, three private AZ subnets, three minimum tasks per service, larger CPU/memory profiles, bounded DB pools, CPU/memory autoscaling and TLS/IAM Kafka. It requires the approved AUL target group, exact consumer-group prefixes, ECR images, S3 buckets and endpoint outputs. The Fargate and RDS values are initial load-test hypotheses, not approved capacity guarantees. DOC-INF-03 and DOC-INF-04 do not define per-service capacity for an individual institution. Replace CPU/memory, task counts, pool limits and database sizing using institution-specific measurements. The global load design figures are not per-institution sizing.

The production data composition must use Multi-AZ RDS, 35-day PITR, Valkey replicas and a monthly RDS backup copy retained for 12 months. This composition does not create a second region or claim region-loss RTO/RPO compliance. The previous multi-region design is not automatically in MVP scope.

## Shared platform contract required before plan/apply

- Shared ECS cluster name and task execution role ARN.
- VPC ID and two QA / three production private application subnets.
- Broker security group and, in production, MSK TLS/IAM bootstrap servers and cluster ARN. The platform owner must allow inbound broker traffic from the C task security groups.
- S3 gateway endpoint prefix list and interface endpoint security groups. The platform owner must allow inbound HTTPS from C task security groups to the shared interface endpoints.
- Existing ALB security group and approved target-group ARN for AUL, with target type `ip` and health check path `/actuator/health/readiness`.
- Data state bucket/key and actual ECR image URIs for every enabled service.
- Execution-role permission to retrieve each C runtime and migration secret and decrypt its KMS key.
- Actual JWT issuer/JWKS endpoints, attendance evidence bucket, S3/KMS resources, Kafka consumer-group prefixes and any upstream topic permissions.

## Validation

Run terraform fmt, init, validate, test, TFLint and Checkov. Then plan against real state outputs and verify that no shared A resource is created, replaced or destroyed. No production apply is included in this PR.
