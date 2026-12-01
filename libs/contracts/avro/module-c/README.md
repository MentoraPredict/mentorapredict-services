# Module C event contracts

This directory contains the Module C-owned Avro payload contracts. It is deliberately isolated under `module-c/`; it does not modify the Module A contract registry, shared envelope, registry CI, or infrastructure.

## Source of truth

The topic catalogue, event names, partition keys, retention periods, and event-envelope rules follow **DOC-C-ARQ-05, version 1.0.0**. The service boundaries and data ownership follow **DOC-C-ARQ-10, version 1.0.0**.

The files describe payloads only. The common CloudEvents 1.0 envelope is transported in Kafka headers and remains owned by Module A. These schemas must not define a second envelope.

## Topic catalogue

| Topic | Producer | Events in the v1 payload union | Partition key | Retention | Contract status |
| --- | --- | --- | --- | --- | --- |
| `mp.aul.aula.v1` | AUL | `AulaCreada`, `EstudianteMatriculado`, `EstudianteRetirado`, `AulaCerrada` | `aulaId` | 7 days | Detailed v1 |
| `mp.aul.unidad.v1` | AUL | `UnidadPublicada` | `aulaId` | 7 days | Detailed v1 |
| `mp.aul.anuncio.v1` | AUL | `AnuncioPublicado` | `aulaId` | 7 days | Detailed v1 |
| `mp.aul.actividad.v1` | AUL | `ActividadRegistrada` | `aulaId` | 30 days | Detailed v1 |
| `mp.att.asistencia.v1` | ATT | `SesionAbierta`, `AsistenciaRegistrada`, `SesionCerrada` | `sesionId` | 30 days | Detailed v1 |
| `mp.att.justificacion.v1` | ATT | `JustificacionSolicitada`, `JustificacionAprobada`, `JustificacionRechazada` | `justificacionId` | 30 days | Detailed v1 |
| `mp.cnt.contenido.v1` | CNT | `ContenidoPublicado`, `ContenidoVersionado`, `ContenidoEnCuarentena` | `contenidoId` | 7 days | Initial skeleton |
| `mp.asg.tarea.v1` | ASG | `TareaPublicada` | `aulaId` | 7 days | Initial skeleton |
| `mp.asg.entrega.v1` | ASG | `EntregaRecibida`, `EntregaCalificada`, `EntregaDevuelta` | `entregaId` | 30 days | Initial skeleton |
| `mp.cue.cuestionario.v1` | CUE | `CuestionarioPublicado` | `cuestionarioId` | 7 days | Initial skeleton |
| `mp.cue.intento.v1` | CUE | `IntentoIniciado`, `IntentoEnviado`, `IntentoCalificado` | `intentoId` | 30 days | Initial skeleton |
| `mp.grd.nota.v1` | GRD | `NotaPublicada`, `NotaCorregida` | `estudianteId` | 90 days | Initial skeleton |
| `mp.grd.periodo.v1` | GRD | `PeriodoCerrado`, `PromedioCalculado` | `aulaId` | 90 days | Initial skeleton |
| `mp.atc.cumplimiento.v1` | ATC | `CumplimientoActualizado`, `AlertaEmitida`, `AlertaResuelta` | `estudianteId` | 30 days | Initial skeleton |
| `mp.anl.tablero.v1` | ANL | `TableroActualizado`, `MetricaRecalculada` | `tableroId` | 7 days | Initial skeleton |
| `mp.rpt.reporte.v1` | RPT | `ReporteSolicitado`, `ReporteGenerado`, `ReporteFallido` | `reporteId` | 30 days | Initial skeleton |
| `mp.rsk.riesgo.v1` | RSK | `CasoCreado`, `CasoRevisado`, `IntervencionRegistrada`, `CasoEscalado`, `CasoCerrado` | `casoId` | 90 days | Initial skeleton |

There are 17 topic-level Avro schema files. Each file is a top-level union of named event records for that topic. This keeps the event payloads explicit while the Kafka envelope remains external to the Avro payload.

## Completed payloads

The AUL and ATT topics contain detailed v1 payload definitions:

- AUL: classroom lifecycle, published units, announcements, and aggregated activity.
- ATT: attendance session lifecycle, individual attendance status, and justification lifecycle.

The activity event contains aggregate counters only. It must not gain free text, IP addresses, device identifiers, or individual browsing history. Attendance justification events carry identifiers and decision timestamps only; private explanations and evidence remain in the protected file workflow.

## Remaining Module C skeletons

CNT, ASG, CUE, GRD, ATC, ANL, RPT, and RSK contain initial record skeletons for their 11 topics. Their event names, producers, partition keys, and retention are recorded here from DOC-C-ARQ-05. The owning service work must complete the domain-specific payload fields before producers or consumers are implemented. Do not treat the three-field skeletons as production-ready business contracts.

## Contract rules

1. Topic names follow `mp.<service>.<aggregate>.vN`.
2. Partition keys are aggregate identifiers from the catalogue. `tenantId` is never a partition key.
3. The payload is Avro; event metadata is the Module A CloudEvents envelope.
4. Delivery is at least once. Consumers must be idempotent by envelope event ID.
5. Additive evolution requires new fields to have defaults. Do not rename fields, change existing types, or remove fields within the same topic version.
6. Do not include secrets, direct student identifiers, names, email addresses, national IDs, free-text justification details, or unnecessary personal data.
7. Changes to shared envelopes, registry deployment, compatibility policy enforcement, and Schema Registry publication remain Module A responsibilities. This PR prepares Module C-owned schema files only.

## Validation

Run:

```bash
python3 libs/contracts/avro/module-c/validate_contracts.py
```

The validator checks JSON syntax, the expected 17 topic files, unique Avro record full names, required payload metadata fields, and the rule that no topic uses `tenantId` as its partition key. It is a repository-level structural check, not a replacement for Avro parser validation or Schema Registry compatibility checks.

## Publication status

These schemas are version-controlled as the initial Module C v1 proposals. They have **not** been registered in the Module A Schema Registry by this change. Registry registration and automated BACKWARD compatibility checks must be completed through the Module A-owned registry and CI integration, without duplicating or taking ownership of those components here.
