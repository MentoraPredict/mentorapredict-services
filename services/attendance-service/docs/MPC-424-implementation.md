# MPC-424: Evidence-backed attendance justifications

## Workflow

1. A representative requests a short-lived upload URL for an attendance record explicitly marked as an unjustified absence.
2. The client uploads the file directly to a private S3 bucket. The attendance API never receives file bytes.
3. The representative submits a non-empty reason and the returned object key. The service checks S3 object metadata before persisting the request.
4. A teacher or tutor approves or rejects the pending request. Approval atomically changes the attendance record to FALTA_JUSTIFICADA.
5. The state transition, audit row and transactional outbox event are committed in one database transaction.
6. An authorized representative, teacher or tutor obtains a short-lived download URL. Issuing that URL writes an audit row recording the authorized download-URL issuance. The service cannot observe the subsequent S3 download.

## Authorization contract

The API validates bearer JWT signatures, expiry, the configured issuer and the configured API audience (`JWT_ISSUER_URI`, `JWT_JWK_SET_URI` and `JWT_AUDIENCE`). Testcontainers verifies forced row-level security on the justification, audit and academic-relationship tables. The shared identity contract defines sub as the opaque actor identifier, tid as the active institution identifier, and REP/DOC as representative/teacher role codes. ATT requires UUID-encoded values for sub and tid to match its persistence identifiers; confirm this encoding with the token issuer. A tutor is a DOC with a separate assignment, not a separate TUT role.

The tenant always comes from the validated tid claim and is set as an immutable request context. An optional X-Tenant-Id header is accepted only when it matches tid and is rejected with HTTP 403 otherwise; client-supplied identity or relationship headers never grant access. Object-level authorization is evaluated on every operation, including calls made by other services such as AUL: a teacher must be assigned to the classroom, a student must be enrolled in it, and a representative must be linked to the student. Inspectors, authorities and administrators have read-only institutional visibility and cannot decide a justification. Relationships come from a tenant-scoped local projection populated from an authorized module B contract; the unconfirmed represented_student_ids token claim is not used. Missing relationships or tenant context deny the request (fail closed). PostgreSQL forced row-level security remains enabled for all tenant-owned tables.

## Validation and failure behavior

Blank reasons, missing evidence references, unsupported media types, oversized objects and evidence objects that are not present in S3 are rejected with HTTP 400. Authorization failures return HTTP 403; conflicting or already-decided state transitions return HTTP 409.

## Evidence policy

Only PDF, JPEG and PNG are accepted. Maximum size is 10 MiB. Signed URLs expire after 10 minutes. The bucket must block public access, enforce encryption at rest and TLS, and use workload identity or an instance role for AWS credentials. Object keys are tenant- and attendance-record-scoped. Signed URLs and file bytes are never written to audit or event payloads. Only the opaque object key is persisted.

## Event delivery

JustificacionSolicitada, JustificacionAprobada and JustificacionRechazada are written to the transactional outbox in the same transaction as their state changes. Evidence download-URL issuance is recorded in the audit table. The service does not claim that a file was downloaded because the bytes are served directly by S3. Kafka delivery remains the responsibility of the shared outbox dispatcher; the HTTP request path does not publish directly to Kafka.
