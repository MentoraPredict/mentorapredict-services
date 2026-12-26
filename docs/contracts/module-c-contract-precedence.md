# Module C contract precedence (MPC-398 / MPC-412)

Module C documents (`DOC-C-ARQ-*`) complement the general architecture; they
never override it. When a Module C document disagrees with a general document,
the general document wins and the C document must be corrected or marked as
historical. This note records the reconciliation applied to the contracts in
this repository so the same rules are visible without opening each document.

The canonical documents are maintained outside this repository. This note does
**not** replace them and does not create a parallel catalogue; it only states
which decision is authoritative for the code and contracts here.

## Precedence

| Topic | Authoritative document | Module C rule |
| --- | --- | --- |
| Envelope, topics, compatibility, delivery | DOC-ARQ-05 v1.4.0 | Use the shared CloudEvents 1.0 envelope and topic catalogue; no second envelope. |
| APIs and gateways | DOC-ARQ-09 v1.3.0 | One public OpenAPI 3.1 facade per module; AUL is Module C's facade. |
| Services and resource ownership | DOC-ARQ-04 | Keep the ten services and their ownership; do not move shared Module A resources into C. |
| Security, identity, JWT | DOC-ARQ-07 v1.2.0 | Use the JWT/roles/claims of the shared MPC-101 contract; no local identity or representative claims. |
| Multi-tenancy | DOC-ARQ-06 | Tenant isolation by `tenantid`; never the partition key. |
| Infrastructure, QA and production | DOC-INF-02 v1.5.0, DOC-INF-03, DOC-REQ-07 v1.3.1 | Reference those documents for topology, SLO and recovery; do not invent values. |
| Data model | DOC-ARQ-10, DOC-C-ARQ-10 | Shared data model governs; C complements. |

## Reconciled decisions

1. **Gateway.** Use the shared AWS API Gateway. There is no Kong and no
   duplicate gateway in Module C.
2. **Runtime.** The initial platform is ECS/Fargate with ECS task roles and the
   shared internal network/ALB. EKS/Helm/IRSA is a later phase, not the initial
   deployment.
3. **REST facade.** AUL (`classroom-service`) is the only public REST/OpenAPI
   facade of Module C. The other nine services do not publish external REST.
   The ATT and CNT fragments in `libs/contracts/openapi/attendance-service.yaml`
   and `libs/contracts/openapi/content-service.yaml` are internal composition
   artifacts for ATT/CNT ownership; they are not public REST deployments,
   controllers or Swagger UI.
4. **Internal calls.** Synchronous calls inside the module use gRPC/Protobuf.
   Between modules there are only asynchronous events (Kafka), commands
   (RabbitMQ) and signals (MQTT); no synchronous A↔B↔C chain.
5. **Identity.** Authorization uses the shared JWT, roles and claims. C does not
   invent representative claims or a second identity mechanism.
6. **Files and evidence.** Files and evidence use the shared `file-service`
   (`mp.fil.*`). ATT does not own a private S3 bucket for evidence.
7. **Events.** Events, topics, CloudEvents, Avro, RabbitMQ commands and MQTT
   signals follow DOC-ARQ-05. Old `DOC-C-ARQ-05 v1.0.0` names and Terraform-only
   names are historical and superseded by the general catalogue.
8. **QA/staging and production.** Topology, criticality, availability, latency,
   backups and recovery are inherited from DOC-INF-02 and DOC-REQ-07. The MVP is
   one independent installation per institution; do not assume a shared
   multi-institution pool.
9. **Ownership.** The ten Module C services keep their responsibilities. Shared
   Module A resources stay in Module A.

## Historical / superseded content

The following are explicitly **not** implementation instructions:

- Any C diagram showing Kong or a duplicated gateway.
- Any C diagram showing EKS/Helm/IRSA as the initial platform.
- Any C document exposing REST directly on ATT, CNT, ASG, CUE, GRD, ATC, ANL,
  RPT or RSK.
- Any C document claiming a Module C-owned S3 bucket for attendance evidence.
- `DOC-C-ARQ-05 v1.0.0` topic names that differ from DOC-ARQ-05 v1.4.0.
- The 11 skeleton Avro schemas previously stored here for services without an
  approved event; they were removed by MPC-411.

## Cross-review

Closing MPC-412 requires a second-person review and acceptance by the Module A
and Module C owners. The source documents live in the documentation repository,
which is not versioned in this repository; the reconciliation above is recorded
here so contract changes can reference it.
