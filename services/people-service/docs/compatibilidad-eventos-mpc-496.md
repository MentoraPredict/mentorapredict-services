# MPC-496: compatibilidad de eventos de PEO

Revisión estática del árbol local; no demuestra aceptación de contratos ni integración desplegada.
El IDL `libs/contracts/avro/mp.b.persona.v1.avdl` contiene los seis registros de PEO y el
snapshot adicional de Identity. No se encontró en el árbol una versión histórica verificable de
esos seis registros. Las variaciones de evolución de la prueba son sintéticas.

| Aspecto | Productor PEO | Identity | Classroom (AUL) | Attendance (ATT) |
| --- | --- | --- | --- | --- |
| Topic | `mp.b.persona.v1` | `mp.b.persona.v1` | Por defecto `mp.peo.persona.v1`; configurable | Por defecto `mp.peo.persona.v1`; configurable |
| Tipo | Seis tipos `PersonaRegistrada`, `DatosPersonalesActualizados`, tres perfiles y `VinculoFamiliarRegistrado` | `EVT-PEO-PersonaRegistroActualizado` | `PersonaActualizada`, `VinculoRepresentanteCreado` y `VinculoRepresentanteRevocado` | `VinculoRepresentanteCreado` y `VinculoRepresentanteRevocado` |
| Envelope | JSON propio con `tipo`, `tenantId`, `occurredAt`, `data` y metadatos | JSON CloudEvents con `type`, `tenantid`, `specversion`, `source` y `data` | JSON provisional; exige `type`, `id`, tenant, correlación y fecha | JSON provisional; exige `type`, `id`, tenant, correlación y fecha |
| Serialización | JSON; el IDL describe `data`, no es Avro binario | JSON CloudEvents | JSON provisional | JSON provisional |
| Clave Kafka | `tenantId` | `tenantId:personId` | No se identificó validación de clave en el analizador revisado; acuerdo pendiente | No se identificó validación de clave en el analizador revisado; acuerdo pendiente |
| Campos de negocio | `personaId`, `estado`; vínculo: `estudianteId`, `representanteId`, `tipo`, `principal` | `personId`, `revision`, `registered` | Persona: `personaId`, `nombreVisible`, `version`; vínculo: `vinculoId`, IDs y `tipoRelacion` o `motivo` | Vínculo: `vinculoId`, IDs y `tipoRelacion` o `motivo` |
| Revisión de entidad | No existe; `schemaVersion` no es revisión | `revision` positiva y monotónica | `version` de persona; vínculos usan fecha del evento | Vínculos usan fecha del evento |
| Resultado | Productor implementado | Incompatible con los eventos actuales | Incompatible: topic por defecto, `tipo` frente a `type`, tipos y campos | Incompatible: topic por defecto, `tipo` frente a `type`, tipos y campos |

Cambiar la configuración del topic por sí solo no corrige envelope, tipo o payload. El campo
`nombreVisible` necesita una decisión de privacidad antes de cualquier adaptación. El IDL
`mp.peo.persona.v1.avdl` no es una versión histórica del IDL de PEO: describe otros eventos.

## Acuerdos pendientes

- PEO e Identity: significado de registro, relación `personId`/`personaId`, revisión persistente,
  snapshot inicial y backfill, clave, envelope, transición y manejo de eventos atrasados.
- PEO, AUL y ATT: creación y revocación de vínculos, `vinculoId`, privacidad, transporte,
  autorización, orden y reconciliación de proyecciones. PEO no produce la revocación descrita.
- ACA: el inventario menciona consumidores propuestos de personas; no se identificó una
  suscripción de PEO aprobada. Acordar necesidades, topic, schema y límites de confianza.
- ADM y ENR: son esqueletos sin consumidores de eventos; el inventario propone consumidores
  y flujos de matrícula, pero no confirma interfaces ni permisos. Acordar datos mínimos,
  productores, consumidores, esquema y manejo de duplicados antes de implementar.
- Plataforma y módulos: envelope común MPC-133, validación de evolución MPC-135, claves,
  compatibilidad, despliegue y migración de consumidores. Mantener deduplicación por evento
  y no asumir orden de entidad sin una revisión contractual.

## Prueba reproducible

La tarea `:services:people-service:verificarContratoAvroPeo` genera seis payloads con
`EventosPeo`, consulta `ValidacionEventoPeo` para cada payload, ausencia y tipo incorrecto
de cada campo y un campo extra, compila
el IDL con Avro Tools y usa las funciones de resolución de
`libs/contracts/validation/module-b-check.py` y `fastavro`. La comparación de claves exactas
añade la política local de privacidad: Avro por sí solo no rechaza campos extra.
Requiere Java, Avro Tools y las dependencias Python documentadas en MPC-570. No modifica
el contrato ni comprueba el broker, CloudEvents ni compatibilidad funcional entre servicios.
