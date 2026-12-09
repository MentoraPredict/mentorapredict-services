# Module C Kafka topics

This module declares the eleven Module C topics. The `82-modulo-c-topics` composition
applies it to the QA Kafka node created by [`62-brokers`](../../compositions/62-brokers/README.md).

The topic catalogue is defined once in `../../modules/modulo-c-catalog`:

| Topic | Partitions | Replication (production) | Retention | Cleanup |
| --- | ---: | ---: | ---: | --- |
| `mp.aul.aula.v1` | 6 | 3 | 90 days | delete |
| `mp.aul.contenido.v1` | 6 | 3 | 30 days | delete |
| `mp.aul.tarea.v1` | 6 | 3 | 30 days | delete |
| `mp.aul.entrega.v1` | 6 | 3 | 365 days | delete |
| `mp.aul.cuestionario.v1` | 6 | 3 | 30 days | delete |
| `mp.aul.intento.v1` | 6 | 3 | 30 days | delete |
| `mp.aul.anuncio.v1` | 6 | 3 | 30 days | delete |
| `mp.aul.actividad.v1` | 6 | 3 | 7 days | delete |
| `mp.grd.libreta-datos.v1` | 6 | 3 | 365 days | delete |
| `mp.rsk.riesgo-conductual.v1` | 6 | 3 | 90 days | delete |
| `mp.rsk.alerta-conductual.v1` | 6 | 3 | 90 days | delete |

`min.insync.replicas` is `2` when the topic has three replicas and `1` on the single-node
QA broker, so the same module works in both layouts.

## QA and production

QA uses the single Kafka node of `62-brokers` behind an internal NLB on port 9092, without
authentication or TLS. The composition therefore overrides the catalogue's replication
factor with `kafka_replication_factor = 1`. Production keeps three replicas and enables
TLS; authentication and IAM will be added with MPC-161, MPC-162, MPC-225 and MPC-228.
