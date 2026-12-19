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

C creates task definitions/services, task security groups, log groups, CPU/memory scaling policies and minimum-running-task alarms. It does **not** create ECS task roles or IAM policies: `80-modulo-c` is the single source of the per-service role and its policy, and this composition reads `service_role_arns` from the layer 80 remote state. In QA that ARN may be the shared `LabRole`; in production it is the dedicated role from layer 80.

A/platform owns the ECS cluster, task execution role, VPC/subnets, ALB/listeners/target groups, ECR repositories, Kafka broker, private endpoints and shared observability. Existing target groups are attached only when explicitly supplied. No second VPC, cluster, ALB, broker or ECR is created.

Tasks run in private subnets with no public IP. Task security groups allow only VPC DNS, declared database/cache/broker/endpoint/S3 destinations, the shared ALB where attached, and explicitly declared service-to-service calls. The shared execution role must retrieve C runtime and migration secrets and decrypt their KMS keys. Current service application.yml files require DB_MIGRATION_USER/DB_MIGRATION_PASSWORD for Flyway at startup, so the layer 80 task policy temporarily grants each task access only to its own migration secret. Move Flyway to a separate one-off migration task before removing that exception.

## Service Connect and the QA task role

Service Connect is **off by default** (`service_connect_enabled = false` in the module). When it is on, the module creates a C-owned AWS Cloud Map namespace and registers each service in it, so a caller resolves the target by its catalogue name and port instead of going through the ALB. It is off because the Learner Lab role (`voclabs`) denies `servicediscovery:CreateHttpNamespace`, which made this layer fail in QA; service discovery in the platform goes through Eureka (see the `60-platform` README, MPC-300).

With it off, no Service Connect alias resolves. Any service-to-service call that relies on one (for example classroom calling attendance over gRPC in QA) must discover its target through Eureka or another path that needs no Cloud Map. The services still start and pass their health checks. Turn it on only in an account whose role may create the namespace.

The layer attaches the task role read from `service_role_arns`: layer 80 owns the role and its policy, and this composition never creates a second one. In QA the Learner Lab cannot create IAM roles, so `service_role_arns` resolves to the shared `LabRole`. `LabRole` is broader than a per-service policy and gives no isolation between Module C services; use it only with synthetic QA data. In production every task uses its dedicated role from layer 80.

## Images

Every Module C service owns a multi-stage `services/<name>/Dockerfile` and a `Dockerfile.dockerignore`. They use the pinned `eclipse-temurin:21-jdk`/`21-jre` images, the Module A Gradle packaging (`:services:<name>:bootJar`), run as UID/GID `10001` and expose port `8080` with a `/actuator/health/readiness` health check. The shared `build-images.yml` workflow builds them for `linux/amd64`/`X86_64`, scans them, starts them with the Compose dependencies and publishes only SHA-tagged images to the existing ECR repositories. No `latest` tag is used and no second pipeline, ECR, cluster or ALB is created.

## QA

The QA example enables all ten catalogue services because each one now has a versioned Dockerfile and its task-definition inputs. QA reuses the per-service databases, secrets and KMS keys already created by `80-modulo-c` and `81-modulo-c-databases`, the shared Module A ECS cluster and the single QA Kafka broker. It uses two private AZ subnets, one task per service, 512/1024 for level-1 services, 256/512 for level-2 services, a Hikari pool of five per service (ten services fit the 50-connection budget) and the single-broker plaintext Kafka listener. The attendance evidence bucket and the shared content bucket must already exist or be provisioned by the approved owner; this composition creates neither.

## Production

The production example configures all ten catalogue services, three private AZ subnets, three minimum tasks per service, larger CPU/memory profiles, bounded DB pools, CPU/memory autoscaling and TLS/IAM Kafka. It requires the approved AUL target group, ECR images and endpoint outputs. Exact consumer-group prefixes, S3 buckets and KMS keys are production inputs of `80-modulo-c`, which owns the task role. The Fargate and RDS values are initial load-test hypotheses, not approved capacity guarantees. DOC-INF-03 and DOC-INF-04 do not define per-service capacity for an individual institution. Replace CPU/memory, task counts, pool limits and database sizing using institution-specific measurements. The global load design figures are not per-institution sizing.

The production data composition must use Multi-AZ RDS, 35-day PITR, Valkey replicas and a monthly RDS backup copy retained for 12 months. This composition does not create a second region or claim region-loss RTO/RPO compliance. The previous multi-region design is not automatically in MVP scope.

## Shared platform contract required before plan/apply

- Shared ECS cluster name and task execution role ARN.
- VPC ID and two QA / three production private application subnets.
- Broker security group and, in production, TLS/IAM bootstrap servers and cluster ARN. The QA broker is the shared `62-brokers` node, which is plaintext and uses no IAM authentication. The platform owner must allow inbound broker traffic from the C task security groups.
- S3 gateway endpoint prefix list and interface endpoint security groups. The platform owner must allow inbound HTTPS from C task security groups to the shared interface endpoints.
- Existing ALB security group and approved target-group ARN for AUL, with target type `ip` and health check path `/actuator/health/readiness`.
- Data state bucket/key and actual ECR image URIs for every enabled service.
- Execution-role permission to retrieve each C runtime and migration secret and decrypt its KMS key.
- Actual JWT issuer/JWKS endpoints and the attendance evidence bucket name used by the container environment. Bucket ARNs, KMS keys, Kafka consumer-group prefixes and upstream topic grants are inputs of `80-modulo-c`.

## Validation

Run terraform fmt, init, validate, test, TFLint and Checkov. Then plan against real state outputs and verify that no shared A resource is created, replaced or destroyed. No production apply is included in this PR.
