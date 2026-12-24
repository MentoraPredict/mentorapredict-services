# QA data of identity-service

This composition creates the data of `identity-service`: its RDS for PostgreSQL database (QA; production will use Aurora) and the Valkey where it keeps the authorization state that each service checks tokens against, as the [authorization state contract](../../../../libs/contracts/identity/authorization-state-contract.md) describes. The database belongs only to `identity-service`; the Valkey is read by every service that serves protected routes. It has not been applied yet.

The password of the database administrator is generated and kept by RDS in Secrets Manager. The roles the service uses are created by `scripts/qa-identity-database.ps1`. Neither security group accepts anybody by default: `60-platform` opens the ports of the service with `data_connections`, and `bastion_security_group_id` opens them for administration.

The cache never evicts keys, is encrypted in transit and at rest, asks for a password and keeps no snapshots. It is a single `cache.t4g.micro` node in QA: while it is down, or empty after a restart until `identity-service` writes the state again, the services reject every request with a token.

Apply it after the network composition and before [`70-edge`](../70-edge/README.md), with a distinct S3 backend key:

- Inputs: `vpc_id`, `data_subnet_ids` and, optionally, `bastion_security_group_id`. Leave `client_security_group_ids` empty when `60-platform` uses `data_connections`.
- `valkey_security_group_id` goes to the compositions of the services that read the state (`60-platform`, `83-modulo-c-ecs` and `84-modulo-b-ecs`).
- The secret `valkey_secret_arn` holds the address with its password in the `url` key: give it to `identity-service` as `IDN_VALKEY_URL`; the other services receive the same value in their own variable. The password is also kept in the Terraform state.

The state of the cache is written by `identity-service`, except `mp:authz:v1:institution:<tid>`, which `tenant-service` writes; `60-platform` opens the port for them and for `audit-service`.

One password gives read and write access. Separate users for the writers and the readers, as the design of the platform expects, are not created yet.
