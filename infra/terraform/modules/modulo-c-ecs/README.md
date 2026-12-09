# Module C ECS/Fargate runtime

Creates only Module C-owned runtime resources: task definitions, Fargate services, task roles and least-privilege policies, task security groups, a C-owned Service Connect namespace, log groups, CPU/memory target tracking and minimum-running-task alarms.

Consumes the shared ECS cluster, execution role, VPC, private subnets, broker security group, S3 endpoint prefix list, interface endpoint security groups and (optionally) an existing ALB security group/target group. It never creates a VPC, ECS cluster, ALB, target group, listener, ECR repository, Kafka broker or shared observability platform.

Tasks use private subnets and no public IP. Runtime task roles are separate from the shared execution role. The role policy exposes only the service's own DB secret, its Valkey secret when enabled, scoped SSM paths, catalogue topics/consumer group, and declared S3 buckets/KMS keys. Migration-owner secrets are not granted to runtime tasks. Internal service-to-service access is denied unless listed in service_dependencies.

Images must use explicit tags or digests; latest is rejected. The module validates Fargate CPU/memory combinations and replica bounds. The shared execution role must be allowed to pull the selected images, write logs, retrieve each task's runtime Secrets Manager secrets and decrypt the associated C KMS keys before apply.

Production profile values are initial load-test hypotheses, not approved capacity guarantees. DOC-INF-03 and DOC-INF-04 do not approve per-service Fargate CPU/memory, database pool or concurrency figures for an individual institution. Replace them with institution-specific measurements before production apply.
