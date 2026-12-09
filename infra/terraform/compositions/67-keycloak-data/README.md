# QA database of Keycloak

The RDS for PostgreSQL database of Keycloak, apart from the one of `identity-service` (QA; production uses Aurora). It has not been applied yet.

RDS generates the password of its administrator and rotates it, so Keycloak does not use it: `scripts/qa-keycloak-database.ps1` creates the role `keycloak` with the password that `scripts/qa-keycloak-secrets.ps1` keeps in Secrets Manager. The security group accepts nobody by default: `60-platform` opens the port for Keycloak with `data_connections`, and `bastion_security_group_id` opens it for administration.

Apply it after the network composition, with its own S3 backend key. Its outputs `database_address`, `database_security_group_id` and `database_master_secret_arn` are used as [the first start of QA](../../../guides/qa-first-start.md) says.
