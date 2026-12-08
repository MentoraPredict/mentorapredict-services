# Production: first start

The order in which production must be started for the first time, and what changes from
[QA](qa-first-start.md).

**Verification state:** production cannot be started yet. Its Terraform does not exist (MPC-350), so
**no step of this guide has been verified**. Where a command exists it is linked; the others are
marked as pending. Complete this guide together with MPC-350 and try it before the first real start.

## What changes from QA

| Topic | QA | Production |
| --- | --- | --- |
| Account and permissions | Learner Lab, `LabRole` | Own account, isolated from QA, with roles of least privilege |
| Terraform state | Bucket created by a script | The [`00-bootstrap`](../terraform/compositions/00-bootstrap/README.md) composition, with access restricted to the Terraform role |
| Availability zones | 2 | 3, with one NAT gateway per zone |
| Databases, independent for each service | RDS PostgreSQL | Aurora PostgreSQL |
| Kafka and RabbitMQ | One node each, without authentication or TLS | Three nodes in three zones, with replication, authentication and TLS |
| Secrets and keys | Of the laboratory | New ones; **none is copied from QA** |
| Recovery region | Not created | `us-west-2` |
| Data | Fictitious test data | Real data only: **no test data and no test accounts** |

## Open points before the first start

| Needed | Task |
| --- | --- |
| Terraform of production, reusing the modules of QA, and deployment of the services by GitOps | MPC-350 |
| How the pipeline signs in to the account, and promotion of the same image digest from QA | Not defined |
| Domain and HTTPS certificate | MPC-553 |
| Protection of the API origin and WAF | MPC-550 |
| Authentication and TLS of the brokers | MPC-161, MPC-162, MPC-225, MPC-228 |
| Least privilege, MFA and session logs of the bastion | MPC-536 |
| Database backups and a restore rehearsal | MPC-352 |
| A writer of the institution state that the authorizer reads; in QA it is loaded by hand | `tenant-service`, without it today |
| Separate Valkey users for `identity-service` and the authorizer | Not created |
| Image signing | MPC-180 |
| Architecture documents that still name another region and database | Documentation pending |

## First start, in order

| Step | What to do | How to check | Command |
| --- | --- | --- | --- |
| 1 | Prepare the account: roles, MFA, budget alerts | The identity in use is the production role, not a personal administrator | Pending (MPC-350) |
| 2 | Create the Terraform state with `00-bootstrap`, with its own names | State in S3, `plan` without changes, locking tried with two concurrent operations | In its README; not tried in production |
| 3 | Create the image repositories and publish the images approved in QA | The digest in production is the one tested | Pending: promotion not implemented |
| 4 | Create the network in three zones | Subnets and NAT gateways in each zone; nothing private has a public address | Pending (MPC-350) |
| 5 | Create the administrative access | A session opens and is logged; an unauthorized one is denied | Pending (MPC-350, MPC-536) |
| 6 | Create the secrets, new ones ([list](#secrets-and-keys)) | Each exists in Secrets Manager; none appears in the repository or in a task definition | Pending |
| 7 | Create Aurora, with backups and deletion protection, then an independent database and its roles for each service | `identity-service` has `idn_migrator` and `idn_app`, as in [its README](../../services/identity-service/README.md) | Pending (MPC-350, MPC-352) |
| 8 | Create brokers and caches | Healthy in three zones; the cache of `identity-service` never evicts keys | Pending (MPC-350) |
| 9 | Deploy the services | Migrations applied; `/actuator/health/readiness` answers `UP` | Pending (MPC-350) |
| 10 | Create the [emergency administrator](#emergency-administrator) | Signing in with password and code works | API calls below; not tried |
| 11 | Publish the edge: domain, certificate, API Gateway, authorizer, origin protection | An authorized request passes, a rejected one does not, and the activation routes are not reachable | Pending (MPC-553, MPC-550) |
| 12 | Rehearse the recovery | A database restored and checked, a service recovered, times recorded | Pending (MPC-352) |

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
| RabbitMQ user and password | Secrets of the brokers |

How the files reach the container, and the script that generates the values, are built for QA in
MPC-662.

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
