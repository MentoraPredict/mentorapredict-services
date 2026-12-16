# Audit record events v1

Contract of the shared audit topic `mp.audit.registro.v1` (DOC-ARQ-05) for MPC-709. Any service writes
to it; `audit-service` is its only consumer. The topic name fixes the major version.

The Kafka key is `<tenant UUID>:<resource UUID>`, so every record about one resource stays in one
partition. The value is a UTF-8 JSON CloudEvents 1.0 envelope. Kafka delivery is at least once:
`audit-service` deduplicates by the event `id`. IDs are lowercase canonical UUIDs and times are UTC.

## Who publishes

The service that serves the data publishes the record, from its own transactional outbox, in the
same transaction as the access or the change. `audit-service` never reads another service's
database or topic to find out about an access: a read does not change anything, so no business
event announces it.

If a service cannot write the record to its outbox, it must reject the access (fail closed).
`audit-service` neither blocks nor authorizes anything; it records and raises alerts.

## Types

| CloudEvent type | Meaning |
| --- | --- |
| `EVT-<SVC>-AccesoDatosPersonalesRegistrado` | Someone read or downloaded personal data, or was denied. |
| `EVT-<SVC>-CambioDatosPersonalesRegistrado` | Someone changed personal data. |

`<SVC>` is the three letters of the service in the catalogue (`PEO`, `GRD`, `ATT`, ...). The
`source` is `urn:mentora:<service>-service`, for example `urn:mentora:people-service`.

## Envelope

The common attributes of `libs/contracts/events/module-c-topics.json` apply (`specversion`, `id`,
`type`, `source`, `time`, `tenantid`, `subject`, `correlationid`, `causationid`, `traceparent`),
with these meanings:

| Attribute | Rule |
| --- | --- |
| `id` | The audit record id. It never changes between publication attempts of the same record. |
| `subject` | `<resourceType>/<resourceId>` |
| `time` | When the access or the change happened, as the source saw it. |
| `producerseq` | Extension. A whole number that grows by one with each record of that `source` and `tenantid`, with no repeats. `audit-service` raises an alert when a number is missing. |

The `source` must be a registered producer of `audit-service`; records of an unknown source are
rejected and counted. Binding the `source` to the broker principal that wrote the record is done with
the topic ACLs of each deployment (one principal per service); without it, any service could write
as another.

## Data

```json
{
  "actorType": "USER",
  "actorId": "0b1c3c3e-5f43-7f7e-9a43-7d0d7b3d9c11",
  "resourceType": "STUDENT",
  "resourceId": "0b1c3c3e-5f43-7f7e-9a43-7d0d7b3d9c12",
  "purpose": "READ_PROFILE",
  "result": "ALLOWED",
  "changes": [
    { "field": "phone", "beforeFingerprint": "<64 hex>", "afterFingerprint": "<64 hex>" }
  ],
  "details": {}
}
```

| Field | Rule |
| --- | --- |
| `actorType` | `USER`, `SERVICE` or `SYSTEM`. |
| `actorId` | UUID of the user or service; absent when `actorType` is `SYSTEM`. |
| `resourceType`, `resourceId` | Kind and UUID of the resource that was read or changed. |
| `purpose` | Code of the declared purpose, up to 64 characters. |
| `result` | `ALLOWED` or `DENIED`. A denied attempt is also recorded. |
| `changes` | Only in change events. Carries the fingerprint of the old and the new value, never the value. The fingerprint is an HMAC-SHA-256 in hexadecimal with a key of the institution. |
| `details` | Optional object with data of the source, without personal data. |

Two keys of `details` have a meaning for `audit-service`:

| Key | Meaning |
| --- | --- |
| `actorRoles` | List of the roles the actor held when it happened. The access report uses it; without it, the roles are rebuilt from the role changes the trail holds. |
| `supportAccess` | `true` when the access was made to give support. It raises a `SUPPORT_ACCESS` alert, one per actor and day. |

The `schemaVersion` of the stored record starts at 1 and grows when the shape of `details` changes
for a source; the topic version does not change for that.

## Records derived from business events

For events that already exist, `audit-service` creates the record itself with one translator per
event type; these records have `origin = DERIVED` and no `producerseq`:

| Event | Record |
| --- | --- |
| `EVT-IDN-PermisosModificados`: a role given or taken, or a direct permission or denial changed | `CHANGE` of `USER_PERMISSIONS` with `before` and `after` of the role or of the scopes. |
| `EVT-IDN-PermisosModificados` without `accountId`: a custom role edited or deleted | `CHANGE` of `ROLE_DEFINITION` with one field for each permission added or taken away. |
| `EVT-TEN-ParametroModificado`: a version of a parameter added or archived | `CHANGE` of `INSTITUTION_PARAMETER` with `before` and `after` of the value. |
| `EVT-TEN-ModuloActivado` and `EVT-TEN-ModuloDesactivado` | `CHANGE` of `INSTITUTION_MODULE` with `before` and `after` of its state. |
| `EVT-IDN-UsuarioCreado` and `EVT-IDN-SesionesRevocadas` | `CHANGE` of the account or of its sessions. |

These changes involve no personal data, so they may carry values in `before` and `after`. Adding a
source means adding one translator.

## Stored data

Only identifiers and metadata are stored. The record never holds the value of a personal field.
