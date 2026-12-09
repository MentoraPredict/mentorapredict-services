# Module C ECS/Fargate runtime

Creates only Module C-owned runtime resources: task definitions, Fargate services, task roles and scoped policies, task security groups, a C-owned Service Connect namespace, log groups, CPU/memory target tracking and minimum-running-task alarms.

Consumes the shared ECS cluster, execution role, VPC/CIDR, private subnets, broker security group, S3 endpoint prefix list, interface endpoint security groups and (optionally) an existing ALB security group/target group. It never creates a VPC, ECS cluster, ALB, target group, listener, ECR repository, Kafka broker or shared observability platform. It only adds egress rules to C-owned task security groups; the platform owner must add inbound broker and interface-endpoint rules for the C task security groups.

Tasks use private subnets and no public IP. Runtime task roles are separate from the shared execution role. Policies scope database secrets, Valkey secrets, SSM paths, Kafka topics/consumer groups and declared S3 buckets/KMS keys to the service.

**Migration credential exception:** the current Spring Boot service configuration requires DB_MIGRATION_USER and DB_MIGRATION_PASSWORD at application startup for Flyway. Until migrations are moved to a separate one-off deployment task, the ECS task role and shared execution role must be able to retrieve that service's owner secret. This is an explicit transitional privilege, not the preferred steady state. Do not broaden it to another service's owner secret.

Images must use explicit tags or digests; latest is rejected. The module validates Fargate CPU/memory combinations and replica bounds. The shared execution role must be allowed to pull images, write logs, retrieve each service's runtime and migration secrets and decrypt their C KMS keys before apply.

Production profile values are initial load-test hypotheses, not approved capacity guarantees. DOC-INF-03 and DOC-INF-04 do not define per-service Fargate CPU/memory, database pool or concurrency figures for an individual institution. Replace them with institution-specific measurements before production apply.
