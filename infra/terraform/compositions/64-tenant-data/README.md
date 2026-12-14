# Database of tenant-service

The RDS for PostgreSQL database `ten` of `tenant-service` (MPC-706), apart from the one of
`identity-service`: RDS in QA, Aurora in production. It has not been applied yet.

RDS generates the password of its administrator and rotates it, so the service does not use it:
`scripts/qa-tenant-database.ps1` creates the roles `ten_app` and `ten_migrator` with the passwords
that `scripts/qa-tenant-secrets.ps1` keeps in Secrets Manager. The security group accepts nobody by
default: `60-platform` opens the port for `tenant-service` with `data_connections`, and
`bastion_security_group_id` opens it for administration.

Apply it after the network composition, with its own S3 backend key. Its outputs `database_address`,
`database_security_group_id` and `database_master_secret_arn` are used as
[the first start of QA](../../../guides/qa-first-start.md) says.
