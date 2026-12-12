# Module events v1

This contract defines what `tenant-service` tells the other services when the administrator of an institution turns a module on or off (MPC-153). The producer is implemented; no consumer is. The documented consumers (IDN, ENR, WEL, RSK, BIL, CNV) are listed in the [institution events summary](../identity-tenant-proposal.md#institution-events) and still have to confirm what they need.

The value is a UTF-8 JSON CloudEvents 1.0 envelope, the same wire format as [the account events](../identity/account-events-v1.md), until the shared envelope of MPC-98 is deployed. The Avro files describe only the fields of `data`: [`tenant-module-activated-v1.avsc`](../avro/tenant-module-activated-v1.avsc) and [`tenant-module-deactivated-v1.avsc`](../avro/tenant-module-deactivated-v1.avsc).

| Topic | CloudEvent type | Source | Key |
| --- | --- | --- | --- |
| `mp.a.modulo.v1` | `EVT-TEN-ModuloActivado` | `urn:mentora:tenant-service` | `<tenant UUID>:<module code>` |
| `mp.a.modulo.v1` | `EVT-TEN-ModuloDesactivado` | `urn:mentora:tenant-service` | `<tenant UUID>:<module code>` |

The topic is meant to be compacted by key, as the event catalogue says: the last event of a key is the current state of that module for that institution. A consumer that starts late reads the topic from the beginning to learn which modules are on.

## Envelope

`specversion` (`1.0`), `id` (the event identifier), `type`, `source`, `tenantid` (the institution), `time` (UTC instant of the change) and `data`. The `tenantId` inside `data` always equals `tenantid`.

## `EVT-TEN-ModuloActivado`

`data` has `tenantId`, `modulo` (code such as `MOD-05`), `fechaInicio` (the UTC date of the change, as `YYYY-MM-DD`) and `parametros`, an object of text values that is empty until the parameters of HU-TEN-003 exist.

## `EVT-TEN-ModuloDesactivado`

`data` has `tenantId`, `modulo`, `instante` (UTC instant of the change) and `politicaDatos`, which is always `CONSERVAR`: turning a module off does not erase its data. `ARCHIVAR` is in the Avro enum for a later decision.

## Delivery

- The event is written to `ten.event_outbox` (shared with the institution events) in the same transaction as the change, its history entry included, so an event never exists without its change and a change never lacks its event.
- A relay sends pending events oldest first and marks one as published only after the broker acknowledged it. If the broker fails, the event stays pending and the ones after it wait, so the order of a module is kept.
- Delivery is at least once. A crash between the acknowledgement and the mark repeats the event with the same `id`. Consumers deduplicate by `id`.
- Asking for the state a module already has changes nothing and publishes nothing.
- With `TEN_EVENTS_ENABLED=false` (the default) the changes are saved and the events wait in the outbox until the relay is turned on.

## Not covered yet

- Compatibility checks of the schemas in CI (MPC-135) and the common envelope (MPC-133, MPC-98). The JSON dates and instants are ISO 8601 text, not the Avro logical types.
- The suspension events (HU-TEN-006). `EVT-TEN-InstitucionCreada` is in [institution-events-v1.md](institution-events-v1.md).
- Whether identity-service consumes these events: the documentation lists IDN as a consumer, but there is no task that needs it yet.
