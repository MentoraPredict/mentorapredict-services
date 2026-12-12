# Database backups of production

AWS Backup copies the databases of [`66`](../66-identity-data), [`67`](../67-keycloak-data) and [`65`](../65-n8n) twice a day, through [`modules/backups`](../../modules/backups), and keeps them 14 days. In the primary region each backup is also copied to a vault of `us-west-2`, from which the [recovery](../../../guides/recovery.md) restores.

The delivery applies it only in production. It uses the existing `LabRole`.

| What | Backed up | Why not |
|---|---|---|
| `identity-service`, Keycloak and `n8n` databases | Yes | |
| Valkey | No | `identity-service` writes its state again |
| Kafka and RabbitMQ | No | Messages in flight are lost with the region |

Removing the layer fails while a vault still holds backups: delete the recovery points first.

## Verification

`terraform test` in `modules/backups` runs with a mocked provider. **It has not been applied in AWS**: whether the Learner Lab lets `LabRole` run these backups and copies is not verified.
