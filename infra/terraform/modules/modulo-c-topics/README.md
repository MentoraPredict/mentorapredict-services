# Module C Kafka topics

This module declares the 17 Module C-owned topics from the canonical contract. The `82-modulo-c-topics` composition applies them to the existing QA Kafka node created by [`62-brokers`](../../compositions/62-brokers/README.md).

The source of truth is `libs/contracts/events/module-c-topics.json`; producer and consumer permissions come from `libs/contracts/events/module-c-service-topics.json`. The Terraform catalogue reads both files directly.

| Topic | Producer | Partitions | Retention | Schema status |
| --- | --- | ---: | ---: | --- |
| `mp.aul.aula.v1` | AUL | 12 | 7 days | registered |
| `mp.aul.unidad.v1` | AUL | 12 | 7 days | registered |
| `mp.aul.anuncio.v1` | AUL | 6 | 7 days | registered |
| `mp.aul.actividad.v1` | AUL | 24 | 30 days | registered |
| `mp.cnt.contenido.v1` | CNT | 6 | 7 days | pending-owner-schema |
| `mp.asg.tarea.v1` | ASG | 12 | 7 days | pending-owner-schema |
| `mp.asg.entrega.v1` | ASG | 24 | 30 days | pending-owner-schema |
| `mp.cue.cuestionario.v1` | CUE | 6 | 7 days | pending-owner-schema |
| `mp.cue.intento.v1` | CUE | 12 | 30 days | pending-owner-schema |
| `mp.grd.nota.v1` | GRD | 12 | 90 days | pending-owner-schema |
| `mp.grd.periodo.v1` | GRD | 6 | 90 days | pending-owner-schema |
| `mp.att.asistencia.v1` | ATT | 24 | 30 days | registered |
| `mp.att.justificacion.v1` | ATT | 6 | 30 days | registered |
| `mp.atc.cumplimiento.v1` | ATC | 12 | 30 days | pending-owner-schema |
| `mp.anl.tablero.v1` | ANL | 6 | 7 days | pending-owner-schema |
| `mp.rpt.reporte.v1` | RPT | 6 | 30 days | pending-owner-schema |
| `mp.rsk.riesgo.v1` | RSK | 6 | 90 days | pending-owner-schema |

The topic module derives partitions and retention from the contract. QA overrides only the replication factor to `1` because the shared broker has one node; broker de producción uses three replicas. `min.insync.replicas` follows the selected replication factor.


## QA and production

QA uses the existing single Kafka node of `62-brokers` behind the internal NLB on port 9092, without TLS or authentication. The composition therefore overrides the contract's replication factor with `kafka_replication_factor = 1`.

AUL writes only its four contract events and reads only its six declared A/B inputs. ATT writes only its two attendance events and reads only aula and persona. The service catalog publishes separate `produced_topics` and `consumed_topics` SSM parameters and a `lake_ingestion_topics` parameter only where the contract allows it. For `mp.aul.actividad.v1`, RSK is the only direct consumer and ANL is a lake-ingestion consumer, not a direct application consumer. No wildcard topic grants are generated.

**Important:** the current QA broker cannot enforce Kafka ACLs because authentication/authorization is not enabled. These lists are the exact authorization input for the platform's future ACL implementation; they are not a substitute for enforced broker ACLs. Do not use real student data until the broker supports authenticated clients.
