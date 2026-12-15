# Account provisioning events v1

This contract defines the integration between People and Identity for MPC-119. The producer in `people-service` still needs to implement the registration snapshot.

The Kafka key is `<tenant UUID>:<person UUID>`. The value is a UTF-8 JSON CloudEvents 1.0 envelope. The Avro IDL files describe only the fields in `data`. The wire format here is JSON pending deployment of the shared envelope and schema registry. IDs are lowercase canonical UUIDs. The Kafka topic fixes the major version.

| Topic | CloudEvent type | Source |
| --- | --- | --- |
| `mp.b.persona.v1` | `EVT-PEO-PersonaRegistroActualizado` | `urn:mentora:people-service` |
| `mp.a.usuario.v1` | `EVT-IDN-UsuarioCreado` | `urn:mentora:identity-service` |
| `mp.a.usuario.v1` | `EVT-IDN-InvitacionSolicitada` | `urn:mentora:identity-service` |
| `mp.a.usuario.v1` | `EVT-IDN-SesionesRevocadas` | `urn:mentora:identity-service` |

The envelope carries `specversion` (`1.0`), event `id`, `type`, `source`, `tenantid`, `time` (UTC instant) and `data`. The Kafka deployment grants write access to each topic to its respective producer.

## Person registration

The [candidate JSON Schema](person-registration-snapshot-v1.schema.json) describes the existing JSON envelope and data without changing the Avro record; the composite Kafka key and monotonic revision are validated outside JSON Schema. Schema validation is not evidence of deployed interoperability.

People publishes a snapshot whenever the registration state changes. The payload contains `personId`, the positive integer `revision` and boolean `registered`. A person can receive an account only when the latest applied revision says they are registered in the institution. An unknown person and a person whose latest revision is inactive both fail confirmation. Identity discards stale or duplicate revisions. A producer backfill must include current registrations when starting a new Identity installation.

## User creation

The payload contains `personId` and `accountId`, the identifier identity-service gives the user. For an account created in Keycloak, while Keycloak issues the tokens, it equals the `sub` claim of its tokens; consumers must not assume so for other access methods. Identity commits the outbox record with the account-person link and reuses the same event ID on every publication attempt. Kafka delivery is at least once. Consumers deduplicate by the event ID. The event represents successful creation and linking. Invitation delivery follows its own retry lifecycle.

## Invitation request

After the user-created event is published, Identity publishes `EVT-IDN-InvitacionSolicitada` with `personId` and `accountId`. The event ID and timestamp are stored with the account link. Publication is retried until Kafka acknowledges it, so consumers must deduplicate by event ID. Acknowledgment confirms only broker publication, not delivery of an email. The recipient lookup, activation link, notification consumer, delivery confirmation and notification retries remain to be defined with the n8n integration. Existing invitations already marked as sent are not published again. If a person is no longer registered when the relay runs, the request remains pending.

## Session revocation

The payload contains `personId`, `accountId` (the identifier of the user) and `revokedBefore` (UTC instant). Every access token of that account in the institution issued up to `revokedBefore` must be rejected; the account is the `sub` claim and the moment of issue is the `iat` claim. Identity applies this rule to its own routes and closes the sessions in Keycloak. Each other service has to apply the event itself, which is not implemented yet. Identity commits the event with the revocation and retries until Kafka acknowledges it, so consumers deduplicate by the event ID and keep the greatest `revokedBefore` per account.
