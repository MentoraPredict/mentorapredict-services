# Module C catalogue

The catalogue composes two canonical contract files instead of maintaining a second list:

- `libs/contracts/events/module-c-topics.json`: the 17 topics owned by Module C, with producer, aggregate, partition key, partition count, retention, schema reference and schema status.
- `libs/contracts/events/module-c-service-topics.json`: explicit `produces` and `consumes` lists for each of the ten services, including approved external A/B topic prefixes.

Terraform reads those files directly. A topic is created by composition `82-modulo-c-topics` only when it is in the Module C-owned catalogue; external A/B topics are consumer dependencies and are never created by C.

AUL publishes only its four topics and consumes only its six declared A/B inputs. ATT publishes only `mp.att.asistencia.v1` and `mp.att.justificacion.v1`, and consumes only `mp.aul.aula.v1` and `mp.peo.persona.v1`. Restricted reads are separated from the analytics lake-ingestion path: RSK is the direct consumer of `mp.aul.actividad.v1`, while ANL receives it only in the `lake_ingestion_topics` list. No wildcard topic list is generated.

Valkey remains enabled only for AUL and CNT. ATT does not receive S3 access: evidence and attachments belong to the shared FIL service.

Some topic schemas are explicitly marked `pending-owner-schema` in the canonical contract. Terraform preserves that status rather than inventing schemas; those events need their owning service's schema before production use.

The restricted-read rule for `mp.aul.actividad.v1` is preserved: RSK is the direct consumer; ANL receives the event only through the declared lake-ingestion path. The composition exposes separate `consumed_topics` and `lake_ingestion_topics` lists so a future broker ACL cannot accidentally turn the analytics ingestion exception into direct application access.

## QA transport limitation

QA consumes the existing Module A Kafka node through its internal NLB. That broker currently has no TLS or client authentication, so the QA environment cannot enforce per-service Kafka ACLs. The catalogue and SSM parameters keep producer/consumer permissions explicit and ready for ACL provisioning when Module A enables an authenticated broker. This is not equivalent to enforced authorization; do not use real student data until that platform capability is deployed.

Sources: DOC-ARQ-05 v1.4.0, DOC-ARQ-06 v1.3.0, and the two versioned contract JSON files.
