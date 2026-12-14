# Institution events v1

This contract defines what `tenant-service` tells the other services when an institution is registered (HU-TEN-001, MPC-150). The producer is implemented; no consumer is. The documented consumers (IDN, PEO, ACA, CNV, AUL) are listed in the [institution events summary](../identity-tenant-proposal.md#institution-events) and still have to confirm what they need.

An installation serves one institution, which exists from the moment identity-service installs it, with only a name. It is **registered** when its administrator has written the AMIE, the funding, the regime, the district and the area. Registration is not a separate request: it is the correction that leaves those five fields written. The first administrator account is not part of it, because identity-service creates it when it installs.

The value is a UTF-8 JSON CloudEvents 1.0 envelope, the same wire format as [the module events](module-events-v1.md), until the shared envelope of MPC-98 is deployed. The Avro file describes only the fields of `data`: [`tenant-institution-created-v1.avsc`](../avro/tenant-institution-created-v1.avsc).

| Topic | CloudEvent type | Source | Key |
| --- | --- | --- | --- |
| `mp.a.institucion.v1` | `EVT-TEN-InstitucionCreada` | `urn:mentora:tenant-service` | `<tenant UUID>` |
| `mp.a.institucion.v1` | `EVT-TEN-ParametroModificado` | `urn:mentora:tenant-service` | `<tenant UUID>` |

## Envelope

`specversion` (`1.0`), `id` (the event identifier), `type`, `source`, `tenantid` (the institution), `time` (UTC instant of the registration) and `data`. The `tenantId` inside `data` always equals `tenantid`.

## `EVT-TEN-InstitucionCreada`

`data` has:

| Field | Meaning |
| --- | --- |
| `tenantId` | The institution. |
| `amie` | The AMIE written when the registration happened. |
| `nombre` | The name at that moment. |
| `modulosContratados` | Codes of the modules the institution has contracted, such as `MOD-05`; may be empty. |
| `fechaInicio` | The date of the registration in Ecuador (`America/Guayaquil`), as `YYYY-MM-DD`. |
| `plan`, `ubicacionDatos` | Absent for now: the platform has no catalogue of plans nor of data locations. They are optional in the Avro file so that adding them later does not break a consumer. |

## Delivery

- The event is written to `ten.event_outbox` in the same transaction as the correction that completes the data and as the `registered_at` mark, so there is no event without a registration nor a registration without its event.
- It is written once. A later correction, even of the AMIE or the name, does not repeat it, and two corrections at the same time produce one event, because the mark is set under the lock of the institution.
- The same relay and the same guarantees as the module events apply: oldest first, marked as published only after the broker acknowledged it, delivery at least once with the same `id` on a repeat, and no publication while `TEN_EVENTS_ENABLED=false`.

## Not covered yet

- Compatibility checks of the schema in CI (MPC-135) and the common envelope (MPC-133, MPC-98).
- The plan and the data location (`plan`, `ubicacionDatos`).
- The suspension events (HU-TEN-006).

## Parameter changes

`EVT-TEN-ParametroModificado` is published when a version of a parameter is added, or when one that had not started is archived. The envelope also carries `actor`, the subject of the token of who made the change, when it identifies a person. audit-service records it in the trail of changes.

| Field of `data` | Value |
| --- | --- |
| `tenantId` | The institution |
| `parametro` | The code of the parameter, such as `GRADING_PERIODS` |
| `accion` | `VERSION_AGREGADA` or `VERSION_ARCHIVADA` |
| `vigenteDesde` | The first day the change applies, as `YYYY-MM-DD` |
| `valorAnterior` | What applied on that day before, as JSON text. Absent when nothing did |
| `valorNuevo` | What applies on that day now, as JSON text. Absent when nothing does |

The text of the supporting document is not published: it is free text.
