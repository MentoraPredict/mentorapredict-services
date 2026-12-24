# Module C catalogue

The catalogue composes two canonical contract files instead of maintaining a second list:

- `libs/contracts/events/module-c-topics.json`: the 17 topics defined in the Module C canonical contract, with producer, aggregate, partition key, partition count, retention, schema reference and schema status.
- `libs/contracts/events/module-c-service-topics.json`: explicit `produces` and `consumes` lists for the ten planned services, including approved external A/B topic prefixes.

Terraform reads those files directly. For this QA promotion, Terraform enables only AUL and ATT; composition `82-modulo-c-topics` provisions only the topics produced by those two services. External A/B topics remain consumer dependencies and are never created by C.

AUL publishes only its four topics and consumes only its six declared A/B inputs. ATT publishes only `mp.att.asistencia.v1` and `mp.att.justificacion.v1`, and consumes only `mp.aul.aula.v1` and `mp.peo.persona.v1`. The broader canonical contract retains restricted-read rules for future services, but the current AUL/ATT promotion does not provision ANL or RSK and therefore grants neither service access. No wildcard topic list is generated.

Valkey is enabled only for AUL. ATT does not receive S3 access: evidence and attachments belong to the shared FIL service.

Some topic schemas are explicitly marked `pending-owner-schema` in the canonical contract. Terraform preserves that status rather than inventing schemas; those events need their owning service's schema before production use.

The restricted-read rule for `mp.aul.actividad.v1` is preserved: RSK is the direct consumer; ANL receives the event only through the declared lake-ingestion path. The composition exposes separate `consumed_topics` and `lake_ingestion_topics` lists so a future broker ACL cannot accidentally turn the analytics ingestion exception into direct application access.

## QA transport limitation

QA consumes the existing Module A Kafka node through its internal NLB. That broker currently has no TLS or client authentication, so the QA environment cannot enforce per-service Kafka ACLs. The catalogue and SSM parameters keep producer/consumer permissions explicit and ready for ACL provisioning when Module A enables an authenticated broker. This is not equivalent to enforced authorization; do not use real student data until that platform capability is deployed.

Sources: DOC-ARQ-05 v1.4.0, DOC-ARQ-06 v1.3.0, and the two versioned contract JSON files.
