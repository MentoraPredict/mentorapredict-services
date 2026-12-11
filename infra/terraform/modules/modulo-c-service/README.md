# Module C service module

Creates the per-service security resources for Module C:

- One KMS key and alias per service.
- One runtime database secret and one migration database secret per service, encrypted with the service key.
- Optional Secrets Manager rotation when the platform supplies a Lambda ARN.
- The single ECS task role for the service, named `mentora-qa-<code>`, with a trust policy restricted to ECS tasks in the account and region. With `create_iam_role = false` the service reuses `existing_role_arn` instead, which is the Learner Lab fallback.
- One least-privilege policy: the service's own runtime and migration secrets, own and shared Module C KMS keys, Module C SSM paths, produced Kafka topics, consumed and lake-ingestion topics, the exact consumer group and the content buckets when the service uses S3. Optional documented exceptions are merged from `additional_policy_json`; no wildcard resource is used.
- SSM parameters for the role ARN, both secret ARNs, database name, topic lists, level and `replicas_min`.

This module is the only owner of the Module C ECS task role. `83-modulo-c-ecs` reads the ARN from the `80-modulo-c` remote state and never creates a second role.

No static access key is created. The task role is assumed by the Fargate task in the shared Module A cluster, so the container receives only short-lived credentials.

`replicas_min` is derived from the service level: 3 for level 1 and 2 for level 2.
