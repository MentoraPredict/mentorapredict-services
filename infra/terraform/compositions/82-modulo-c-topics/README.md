# Module C Kafka topics

This composition creates only the six topics owned by the functional AUL and ATT services, using the canonical topic and service-access contracts. It consumes the existing Module A broker; it never creates Kafka, an ECS cluster, a VPC, a load balancer or a separate compute platform.

QA uses the single Kafka node from `62-brokers` behind the existing internal NLB on port 9092. That broker currently has no TLS or client authentication, so QA topic ACLs cannot be enforced. The Terraform provider connects through the existing NLB; the runner must have network access to that private endpoint.

The catalogue retains the contract's three-replica production value, while QA overrides it to one because the shared broker has one node. Topic partitions and retention remain those defined in the contract. The three previously missing topics are now included: `mp.aul.unidad.v1`, `mp.att.asistencia.v1` and `mp.att.justificacion.v1`.

Use a separate backend key for this composition. Do not apply until the 80 data layer and 81 database layer have been applied and the QA broker is reachable. Review the plan to confirm it creates only the AUL/ATT topic set and does not modify shared broker resources.

The per-service producer, direct-consumer and lake-ingestion lists are exported in the 80 data layer as SSM parameters. Restricted reads remain distinct and no wildcard permissions are generated. Actual broker ACL enforcement remains dependent on the Module A Kafka authentication/authorizer work.
