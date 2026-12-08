# Module C Kafka topics

This composition creates the eleven Module C topics on the QA Kafka node produced by
[`62-brokers`](../62-brokers/README.md). It does not create brokers, storage or the node.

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

`min.insync.replicas` follows the replication factor: `2` with three replicas and `1` on the
single-node QA broker.

## Apply

Use the output `kafka_bootstrap_servers` of `62-brokers`: an internal NLB address on port
9092, without authentication or TLS. Keep `kafka_replication_factor = 1` while QA has one
broker.

```bash
cp backend.hcl.example backend.hcl
cp qa.tfvars.example qa.tfvars
terraform init -backend-config=backend.hcl
terraform plan -var-file=qa.tfvars -out=82-modulo-c-topics.tfplan
terraform apply 82-modulo-c-topics.tfplan
```

Production keeps three replicas, enables TLS and adds authentication through MSK with IAM
in MPC-161, MPC-162, MPC-225 and MPC-228. No static Kafka password is stored.
