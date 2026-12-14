# Production: first start

The order in which production must be started for the first time, and what changes from
[QA](qa-first-start.md).

**Verification state:** **nothing here has been run**. A merge into `main` creates production in a
Learner Lab ([continuous delivery](../../.github/DEPLOY.md#configure-production)), checked offline
only. It is not ready for real data: the domain, the protection of the API, brokers with
authentication are missing, and the [recovery](recovery.md) was never rehearsed. Complete this guide
with MPC-350 before the first real start.

## What changes from QA

| Topic | QA | Production |
| --- | --- | --- |
| Account and permissions | Learner Lab, `LabRole` | Own account, isolated from QA, with roles of least privilege |
| Terraform state | Bucket created by a script | The [`00-bootstrap`](../terraform/compositions/00-bootstrap/README.md) composition, with access restricted to the Terraform role |
| Availability zones | 2, with one NAT gateway | 2, with one NAT gateway per zone ([pending to reconcile](#two-zones-pending-to-reconcile)) |
| Databases, independent for each service | RDS PostgreSQL | Aurora PostgreSQL |
| Kafka and RabbitMQ | One node each, without authentication or TLS | Three nodes over two zones, with replication, authentication and TLS |
| Secrets and keys | Of the laboratory | New ones; **none is copied from QA** |
| Recovery region | Not created | Backups, images and secrets copied to `us-west-2`, [rebuilt there](recovery.md) when needed |
| Data | Fictitious test data | Real data only: **no test data and no test accounts** |

### Two zones, pending to reconcile

Decided on 2026-12-08 to keep the current phase simple: production uses two availability zones, while
the architecture documents (DOC-INF-01, DOC-INF-02 and DOC-INF-05) ask for three. Kafka and RabbitMQ
keep working if the second zone is lost, but stop if the first one is, because two of their three
nodes are there. So `RNF-FIA-007` (zone failure: no data lost, recovered in 5 minutes) is not met by
the messaging. Review it before operating with real data.

## What the Terraform already accepts

Production uses the layers and the order of QA, each with its own state and variables file.

| Layer | Setting for production |
| --- | --- |
| `40-network` | `entorno = "produccion"` and two `zonas`: a NAT gateway in each zone |
| `57-connectivity`, `60-platform`, `62-brokers`, `65-n8n`, `70-edge` | `environment = "produccion"`, which also names the resources `mp-prod-*` |
| `62-brokers`, brokers | `kafka = { nodes = 3 }` and `rabbitmq` with `nodes = 3` and `cookie_secret_arn` ([three nodes](../terraform/compositions/62-brokers/README.md#three-nodes)) |
| `68-backups` | `database_arns` of `63`, `64`, `65`, `66` and `67`, `role_arn` and `copy_region = "us-west-2"` |
| `66-identity-data` | [`prod.tfvars.example`](../terraform/compositions/66-identity-data/prod.tfvars.example): Aurora and a Valkey replica |
| `67-keycloak-data` | [`prod.tfvars.example`](../terraform/compositions/67-keycloak-data/prod.tfvars.example): Aurora |
| `64-tenant-data` | [`prod.tfvars.example`](../terraform/compositions/64-tenant-data/prod.tfvars.example): Aurora |
| `63-audit-data` | [`prod.tfvars.example`](../terraform/compositions/63-audit-data/prod.tfvars.example): Aurora |
| `60-platform`, Keycloak | Two tasks or more, with `cluster_ports = [7800, 57800]` so they share their sessions |

Aurora is created with deletion protection, a final snapshot and seven days of backups. The delivery
passes the three nodes of each broker; applying by hand needs them in the variables file.

The scripts that prepare the secrets are those of QA, with another prefix:

```powershell
$env:MENTORA_SECRET_PREFIX = "mp-prod"
```

## Open points before the first start

| Needed | Task |
| --- | --- |
| Variables of production for every layer, and deployment of the services by GitOps | MPC-350 |
| The pipeline signs in with session credentials kept as secrets; a real account needs a role without long-lived keys | Not defined |
| Domain and HTTPS certificate | MPC-553 |
| Protection of the API origin and WAF | MPC-550 |
| Authentication and TLS of the brokers | MPC-161, MPC-162, MPC-225, MPC-228 |
| Least privilege, MFA and session logs of the bastion | MPC-536 |
| Database backups and a restore rehearsal | MPC-352 |
| Separate Valkey users for `identity-service` and the authorizer | Not created |
| Image signing | MPC-180 |
| Architecture documents that still name another region and database | Documentation pending |

## First start, in order

| Step | What to do | How to check | Command |
| --- | --- | --- | --- |
| 1 | Prepare the account: roles, MFA, budget alerts | The identity in use is the production role, not a personal administrator | Pending (MPC-350) |
| 2 | Create the Terraform state with `00-bootstrap`, with its own names | State in S3, `plan` without changes, locking tried with two concurrent operations | In its README; not tried in production |
| 3 | Create the image repositories and publish the images approved in QA | The digest in production is the one tested | [Done by the workflow](../../.github/DEPLOY.md#configure-production); not tried |
| 4 | Create the network in two zones | Subnets and NAT gateways in each zone; nothing private has a public address | `40-network`; not tried |
| 5 | Create the administrative access | A session opens and is logged; an unauthorized one is denied | Pending (MPC-350, MPC-536) |
| 6 | Create the secrets, new ones ([list](#secrets-and-keys)) | Each exists in Secrets Manager; none appears in the repository or in a task definition | Pending |
| 7 | Create Aurora, with backups and deletion protection, then an independent database and its roles for each service | `identity-service` has `idn_migrator` and `idn_app`, as in [its README](../../services/identity-service/README.md) | `64`, `66` and `67`, then the database scripts of QA; not tried |
| 8 | Create brokers and caches | Healthy in two zones; the cache of `identity-service` never evicts keys | Pending (MPC-350) |
| 9 | Deploy the services | Migrations applied; `/actuator/health/readiness` answers `UP` | Pending (MPC-350) |
| 10 | Create the [emergency administrator](#emergency-administrator) | Signing in with password and code works | API calls below; not tried |
| 11 | Publish the edge: domain, certificate, API Gateway, authorizer, origin protection | An authorized request passes, a rejected one does not, and the activation routes are not reachable | Pending (MPC-553, MPC-550) |
| 12 | Rehearse the recovery | A database restored and checked, a service recovered, times recorded | [Recovery](recovery.md); not tried (MPC-352) |

## Secrets and keys

Generate new values for production, store them in Secrets Manager and never write them in the
repository, Terraform variables or task definitions. The Terraform state can still hold some of them,
such as the cache password: restrict who reads it.

| Value | Used as |
| --- | --- |
| Passwords of the database roles | `DB_PASSWORD`, `DB_MIGRATION_PASSWORD` |
| RSA signing key, PKCS#8 PEM, at least 2048 bits | `IDN_SIGNING_KEY_FILE` |
| Key of 32 bytes in base64 that encrypts the second factors | `IDN_EMERGENCY_KEY_FILE` |
| Random secret of at least 32 characters, only for the first start | `IDN_EMERGENCY_BOOTSTRAP_SECRET` |
| Address and password of the cache of `identity-service` | `IDN_VALKEY_URL`, and `valkeyUrl` of the authorizer secret |
| API key of the usage plan | `usageKey` of the authorizer secret |
| RabbitMQ user, password and Erlang cookie | Secrets of the brokers |

The scripts of QA generate them and the task definitions read them from Secrets Manager, as the
[guide of QA](qa-first-start.md) shows. Keycloak adds the secrets of
`qa-keycloak-secrets.ps1`.

Losing the key of the second factors makes the emergency accounts unusable, and losing the signing
key forces a new one. Keep a protected copy of both and write down who can recover them.

## Emergency administrator

It is the account that still works when the external sign-in methods do not. Create it from the
bastion; the activation routes are not published in the API Gateway. See
[its description](../../services/identity-service/README.md#emergency-administrators).

1. Start `identity-service` with `IDN_EMERGENCY_BOOTSTRAP_SECRET`.
2. `POST /v1/emergency-activations` with `username`, `activationSecret` and `password` (14 to 128
   characters).
3. Add the returned secret to an authenticator application.
4. `POST /v1/emergency-activations/confirmation` with `username`, `password` and `code`.
5. Remove `IDN_EMERGENCY_BOOTSTRAP_SECRET`, deploy again and delete the secret.
6. Check `POST /v1/emergency-sessions` with a new code.

Do not leave the password or the secret of the second factor in the shell history, in logs or in a
shared document.

## Backups and protection against deletion

- Automatic and verified backups of every database. The objectives of the first installation are a
  recovery point of 24 hours and a recovery time of 8 hours (MPC-352).
- Rehearse a restore outside production, with test data, and record the times and the result.
- Deletion protection on the databases. Do not allow the state bucket, the KMS keys or the image
  repositories to be removed without a second person.
- Review every plan before applying it; one that destroys or replaces data stops the start.

## Before the first real user

- [ ] Every step above was run and its check passed.
- [ ] No secret, key or account comes from QA.
- [ ] No test person, account or data was loaded.
- [ ] The bootstrap secret was removed.
- [ ] HTTPS works with the final domain, and the API cannot be reached around the edge.
- [ ] Backups ran and a restore was rehearsed.
- [ ] Another person of the team reviewed the result.
