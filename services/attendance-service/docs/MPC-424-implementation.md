# MPC-424: Evidence-backed attendance justifications

## Workflow

1. The representative uploads the evidence to the Module A file service and obtains a file identifier.
2. The representative submits a non-empty reason and that file identifier for an attendance record explicitly marked as an unjustified absence.
3. ATT persists the identifier as-is. It does not receive file bytes, does not expose direct storage access and does not validate the analysis state of the file.
4. A teacher or tutor approves or rejects the pending request. Approval atomically changes the attendance record to FALTA_JUSTIFICADA.
5. The state transition, audit row and transactional outbox event are committed in one database transaction.
6. Evidence is downloaded from the Module A file service. ATT does not issue upload or download URLs.

## Authorization contract

The gRPC listener validates bearer JWT signatures, expiry, the configured issuer and the configured API audience (`JWT_ISSUER_URI`, `JWT_JWK_SET_URI` and `JWT_AUDIENCE`). Testcontainers verifies forced row-level security on the justification, audit and academic-relationship tables. The shared identity contract defines sub as the opaque actor identifier, tid as the active institution identifier, and REP/DOC as representative/teacher role codes. ATT requires UUID-encoded values for sub and tid to match its persistence identifiers; confirm this encoding with the token issuer. A tutor is a DOC with a separate assignment, not a separate TUT role.

The tenant always comes from the validated tid claim and is set as an immutable request context. Client-supplied identity or relationship metadata never grants access. Object-level authorization is evaluated on every operation, including calls made by other services such as AUL: a teacher must be assigned to the classroom, a student must be enrolled in it, and a representative must be linked to the student. Inspectors, authorities and administrators have read-only institutional visibility and cannot decide a justification. Relationships come from a tenant-scoped local projection populated from an authorized module B contract; the unconfirmed represented_student_ids token claim is not used. Missing relationships or tenant context deny the request (fail closed). PostgreSQL forced row-level security remains enabled for all tenant-owned tables.

## Validation and failure behavior

A blank reason or a missing evidence file identifier is rejected with an invalid-argument gRPC status. Authorization failures map to permission-denied; conflicting or already-decided state transitions map to a conflict status.

## Evidence policy

ATT stores the opaque file identifier issued by the Module A file service. It does not accept, proxy or inspect file bytes, and it does not issue signed URLs. There is no `mp.fil.*` contract in this repository, so ATT does not validate content type, size or analysis state. The identifier is tenant- and attendance-record-scoped by the calling workflow, not by ATT storage.

The legacy evidence-grant RPCs and the legacy object-key fields remain in the Protobuf contract marked deprecated because the breaking-change check forbids deleting them. ATT ignores the fields and answers the RPCs with `UNIMPLEMENTED`; new callers must use the file-service identifier.

## Event delivery

JustificacionSolicitada, JustificacionAprobada and JustificacionRechazada are written to the transactional outbox in the same transaction as their state changes. Kafka delivery remains the responsibility of the shared outbox dispatcher; the gRPC request path does not publish directly to Kafka.

## Migration

Migration V6 drops the legacy object-key column and the constraint that referenced it. V2 and V5 remain unchanged as historical migrations.
