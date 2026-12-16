# Account provisioning events v1

This contract defines the integration between People and Identity for MPC-119. The producer in `people-service` still needs to implement the registration snapshot.

The Kafka key is `<tenant UUID>:<person UUID>`. The value is a UTF-8 JSON CloudEvents 1.0 envelope. The Avro IDL files describe only the fields in `data`. The wire format here is JSON pending deployment of the shared envelope and schema registry. IDs are lowercase canonical UUIDs. The Kafka topic fixes the major version.

| Topic | CloudEvent type | Source |
| --- | --- | --- |
| `mp.b.persona.v1` | `EVT-PEO-PersonaRegistroActualizado` | `urn:mentora:people-service` |
| `mp.a.usuario.v1` | `EVT-IDN-UsuarioCreado` | `urn:mentora:identity-service` |
| `mp.a.usuario.v1` | `EVT-IDN-InvitacionSolicitada` | `urn:mentora:identity-service` |
| `mp.a.usuario.v1` | `EVT-IDN-SesionesRevocadas` | `urn:mentora:identity-service` |
| `mp.a.usuario.v1` | `EVT-IDN-PermisosModificados` | `urn:mentora:identity-service` |

The envelope carries `specversion` (`1.0`), event `id`, `type`, `source`, `tenantid`, `time` (UTC instant) and `data`. `EVT-IDN-PermisosModificados` also carries `actor`, the subject of the token of who made the change, when somebody was signed in. The Kafka deployment grants write access to each topic to its respective producer.

## Person registration

The [candidate JSON Schema](person-registration-snapshot-v1.schema.json) describes the existing JSON envelope and data without changing the Avro record; the composite Kafka key and monotonic revision are validated outside JSON Schema. Schema validation is not evidence of deployed interoperability.

People publishes a snapshot whenever the registration state changes. The payload contains `personId`, the positive integer `revision` and boolean `registered`. A person can receive an account only when the latest applied revision says they are registered in the institution. An unknown person and a person whose latest revision is inactive both fail confirmation. Identity discards stale or duplicate revisions. A producer backfill must include current registrations when starting a new Identity installation.

## User creation

The payload contains `personId` and `accountId`, the identifier identity-service gives the user. For an account created in Keycloak, while Keycloak issues the tokens, it equals the `sub` claim of its tokens; consumers must not assume so for other access methods. Identity commits the outbox record with the account-person link and reuses the same event ID on every publication attempt. Kafka delivery is at least once. Consumers deduplicate by the event ID. The event represents successful creation and linking. Invitation delivery follows its own retry lifecycle.

## Invitation request

After the user-created event is published, Identity publishes `EVT-IDN-InvitacionSolicitada` with `personId` and `accountId`. The event ID and timestamp are stored with the account link. Publication is retried until Kafka acknowledges it, so consumers must deduplicate by event ID. Acknowledgment confirms only broker publication, not delivery of an email. The recipient lookup, activation link, notification consumer, delivery confirmation and notification retries remain to be defined with the n8n integration. Existing invitations already marked as sent are not published again. If a person is no longer registered when the relay runs, the request remains pending.

## Internal invitation notice (RabbitMQ)

Besides the event above, identity-service queues a notice for the internal automation (n8n) in the RabbitMQ queue `q.itg.avisar-invitacion`, through the default exchange. It is not a CloudEvent and names no person:

```json
{"type": "invitation-notice", "eventId": "<UUID>", "institutionId": "<UUID>", "occurredAt": "<UTC instant>"}
```

`eventId` and `occurredAt` are those of `EVT-IDN-InvitacionSolicitada`. The queue is durable and of type quorum, with no other argument: everybody who declares it must give exactly these, or RabbitMQ refuses the declaration. The message is persistent, and identity-service marks it as sent only when the broker confirms it and does not return it as unroutable, so a consumer may receive it twice.

The notice does not wait for Kafka: it only needs an invitation not sent yet and a person registered in the institution. It is off unless `IDN_NOTICES_ENABLED=true`; pending invitations are queued when it is turned on. The invitations that existed before this notice did are not queued. It informs that an invitation was requested; it does not send it to the person.

## Session revocation

The payload contains `personId`, `accountId` (the identifier of the user) and `revokedBefore` (UTC instant). Every access token of that account in the institution issued up to `revokedBefore` must be rejected; the account is the `sub` claim and the moment of issue is the `iat` claim. Identity applies this rule to its own routes and closes the sessions in Keycloak. Each other service has to apply the event itself, which is not implemented yet. Identity commits the event with the revocation and retries until Kafka acknowledges it, so consumers deduplicate by the event ID and keep the greatest `revokedBefore` per account.

## Permission changes

Published when a role is given to a user or taken from one (MPC-723), and when a direct permission or denial of a user changes (MPC-147). The key is `<tenant UUID>:<person UUID>`, as for the other events of a user.

| Field of `data` | Value |
| --- | --- |
| `personId` | The person of the user. For an administrator account, which belongs to no person, it equals `accountId` |
| `accountId` | The identifier of the user, the `sub` claim of the tokens identity-service issues |
| `role` | Only for a change of roles: the role given or taken, a base code or `CUSTOM:<uuid>` |
| `permission` | Only for a direct permission or denial: its code. The event carries `role` or `permission`, never both |
| `effect` | Only for a direct permission or denial: `GRANT` or `DENY` |
| `before` | What was held before the change: the role, or the letters of the scopes covered. Absent when nothing was held |
| `after` | What is held after it, the same way. Absent when it was taken away |

It carries no personal data and does not say what the user may do now: a consumer forgets what it keeps for (`tenantid`, `accountId`) and asks `GET /v1/me/permissions` again. Identity commits the event in the transaction that changes the role and retries until Kafka acknowledges it, so consumers deduplicate by the event ID; forgetting twice is harmless. A token of a Keycloak account linked to the user may carry another `sub`: what a consumer keeps for it is not found by `accountId` and lasts until it expires (60 seconds). A request that changes nothing publishes nothing.

A change to the permissions of a custom role, and deleting it, publishes the same event with only `role`, without `personId` or `accountId`: a consumer then forgets every answer of that institution. `before` and `after` are the permission codes of the role separated by commas, and `after` is absent when the role was deleted. The key is `<tenant UUID>:<role UUID>`. Changing only the name publishes nothing. A change that takes access away (taking a role, removing or narrowing a direct grant, adding or widening a denial) also publishes `EVT-IDN-SesionesRevocadas`, which is what stops the tokens already issued.

Not published:

- Creating a custom role, because nobody holds it yet.
- Creating an administrative account with its role, because nobody can have asked for the permissions of an account that did not exist.
