# Module C ECS/Fargate runtime

Creates only Module C-owned runtime resources: task definitions, Fargate services, task security groups, log groups, CPU/memory target tracking and minimum-running-task alarms. An optional C-owned Service Connect namespace is created only when `service_connect_enabled = true`; it is off by default because the AWS Academy Learner Lab denies `servicediscovery:CreateHttpNamespace`. When it is off, attach the extra ports of a dependency through an internal NLB with `extra_target_groups`.

Consumes the shared ECS cluster, execution role, VPC/CIDR, private subnets, broker security group, S3 endpoint prefix list, interface endpoint security groups and (optionally) an existing ALB security group/target group. It never creates a VPC, ECS cluster, ALB, target group, listener, ECR repository, Kafka broker or shared observability platform. It only adds egress rules to C-owned task security groups; the platform owner must add inbound broker and interface-endpoint rules for the C task security groups.

**Task roles are not created here.** `80-modulo-c` is the single source of the per-service ECS task role and its least-privilege policy. This module receives `task_role_arns` and fails validation when an enabled service has no ARN. In QA the ARN may be the shared `LabRole`; in production it is the dedicated role created by layer 80.

Tasks use private subnets and no public IP. The shared execution role must be allowed to pull images, write logs, and retrieve each service's runtime and migration secrets and decrypt their C KMS keys before apply.

**Migration credential exception:** the current Spring Boot service configuration requires DB_MIGRATION_USER and DB_MIGRATION_PASSWORD at application startup for Flyway. Until migrations are moved to a separate one-off deployment task, the task role and shared execution role must be able to retrieve that service's owner secret. This is an explicit transitional privilege owned by layer 80, not the preferred steady state. Do not broaden it to another service's owner secret.

Images must use explicit tags or digests; latest is rejected. The module validates Fargate CPU/memory combinations and replica bounds.

Production profile values are initial load-test hypotheses, not approved capacity guarantees. DOC-INF-03 and DOC-INF-04 do not define per-service Fargate CPU/memory, database pool or concurrency figures for an individual institution. Replace them with institution-specific measurements before production apply.
