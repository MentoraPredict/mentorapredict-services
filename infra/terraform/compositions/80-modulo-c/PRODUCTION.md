# Module C production data layer

Use this composition with an isolated backend key such as \`80-modulo-c-production/terraform.tfstate\`. Do not reuse the QA state.

The production example configures:
- a per-institution PostgreSQL instance with Multi-AZ standby, 35-day native PITR, deletion protection and final snapshot;
- a three-node Valkey replication group with 35-day snapshot retention;
- one C-owned KMS key for the data resources and per-service keys/secrets;
- one daily RDS backup rule retained for 35 days and a monthly copy retained for 365 days in a separate vault in the same approved region;
- no second-region replica or warm standby.

The initial \`db.r7g.large\` and \`cache.r7g.large\` values in \`prod.tfvars.example\` are starting estimates only. DOC-INF-03 and DOC-INF-04 do not approve the production database/cache sizing for a specific institution. Replace the classes and storage limits using measured concurrent sessions, query latency, IOPS, cache hit ratio, peak throughput and the institution's user population before production apply.

This composition owns the C data layer and the single per-service ECS task role. The VPC, data subnets, private endpoints and broker remain shared-platform inputs. Production keeps \`create_service_roles = true\` and \`existing_service_role_arn = null\`; \`83-modulo-c-ecs\` reads the ARNs from this layer's remote state and does not create a second role.

The monthly backup copy is regional, not cross-region. It does not by itself prove the region-loss RTO/RPO in DOC-REQ-07. The MVP's single-region/per-institution recovery scope must be reconciled with those formal quality targets before claiming region-loss compliance.
