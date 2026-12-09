# Attendance Service (ATT)

## Responsibility

Owns attendance sessions, explicit attendance records and the absence-justification workflow. A missing attendance record is never interpreted as an absence. Evidence bytes are stored in a private S3 bucket and never pass through this service.

## HTTP API

The OpenAPI 3.1 contract is libs/contracts/openapi/attendance-service.yaml.

| Method | Route | Purpose |
| --- | --- | --- |
| POST | /v1/sesiones | Open an attendance session |
| GET | /v1/sesiones/{sesionId} | Read a session |
| POST | /v1/sesiones/{sesionId}/cierre | Close a session idempotently |
| POST | /v1/asistencias | Record attendance |
| GET | /v1/sesiones/{sesionId}/asistencias | List explicit attendance records |
| POST | /v1/justificaciones/evidencias/upload-url | Create a short-lived S3 upload URL |
| POST | /v1/justificaciones | Submit an absence justification |
| GET | /v1/justificaciones/{id} | Read a justification |
| POST | /v1/justificaciones/{id}/approval | Approve a justification |
| POST | /v1/justificaciones/{id}/rejection | Reject a justification |
| GET | /v1/justificaciones/{id}/evidence | Create an audited S3 download URL |

## Authentication and authorization

Business routes require a valid bearer JWT. The shared identity contract defines sub as the actor identifier, tid as the active institution identifier, and REP/DOC as representative/teacher role codes. A tutor is a DOC with a separate assignment, not a separate TUT role. The tenant always comes from the validated tid claim; an optional X-Tenant-Id header is accepted only when it matches tid and is rejected with HTTP 403 otherwise. Clients cannot select or override the institution.

The service applies RBAC together with object-level rules on every operation: a teacher must be assigned to the classroom, a student must be enrolled in it, and a representative must be linked to the student. Inspectors, authorities and administrators have read-only institutional visibility and cannot decide a justification. The relationships come from a tenant-scoped local projection populated from an authorized module B contract; the unconfirmed represented_student_ids token claim is not used. When a required relationship or the tenant context is missing, the operation is denied (fail closed).

PostgreSQL applies forced row-level security using transaction-local app.tenant_id for every tenant-owned table, including the academic-relationship projection.

## Justification and evidence workflow

1. A representative requests an upload URL for an attendance record explicitly marked FALTA_INJUSTIFICADA.
2. The client uploads the file directly to private S3. The service never receives or proxies file bytes.
3. The representative submits a non-empty reason and the returned object key. The service validates the object using S3 HeadObject before saving the request.
4. A teacher or tutor approves or rejects the pending request. Approval atomically changes the attendance record to FALTA_JUSTIFICADA.
5. State transitions, audit rows and transactional outbox events are committed in the same database transaction.
6. An authorized representative, teacher or tutor can obtain a short-lived download URL. Issuing the URL creates an audit row. The service cannot observe whether the client subsequently downloads the object from S3.

Allowed evidence types are PDF, JPEG and PNG. Maximum size is 10 MiB. Signed URLs expire after 10 minutes. The bucket must block public access, enforce encryption at rest and TLS, and use workload identity or an instance role for AWS credentials. Object keys are tenant- and attendance-record-scoped.

## Events

JustificacionSolicitada, JustificacionAprobada and JustificacionRechazada are stored atomically in the transactional outbox. Evidence download-URL issuance is recorded in the audit table. The service does not emit a download-completed event because S3 serves the bytes directly and the service cannot observe the transfer. A shared outbox dispatcher publishes the justification lifecycle events to Kafka.

| Topic | Events |
| --- | --- |
| `mp.att.asistencia.v1` | SesionAbierta, AsistenciaRegistrada, SesionCerrada |
| `mp.att.justificacion.v1` | JustificacionSolicitada, JustificacionAprobada, JustificacionRechazada |

The payloads are the Avro contracts in `libs/contracts/avro/module-c/att/`. The
CloudEvents envelope (including `tenantid`) is shared with Module A and is not
part of the Avro payload. The only public OpenAPI facade remains AUL's; the
`openapi/attendance-service.yaml` file is an internal composition fragment, not
a deployed REST API.

## Configuration

| Variable | Purpose |
| --- | --- |
| DB_URL, DB_USER, DB_PASSWORD | Application database |
| DB_MIGRATION_URL, DB_MIGRATION_USER, DB_MIGRATION_PASSWORD | Flyway database role |
| JWT_ISSUER_URI | Trusted JWT issuer |
| JWT_JWK_SET_URI | Trusted issuer JWK set endpoint |
| JWT_AUDIENCE | Expected API audience in the access token |
| AWS_REGION | S3 bucket region |
| ATTENDANCE_EVIDENCE_BUCKET | Private evidence bucket |

AWS credentials are resolved through the AWS SDK default provider chain. Use workload identity or an instance role in deployed environments. Never store credentials in repository files.

## Verification

Run the service checks with:

- ./gradlew :services:attendance-service:spotlessApply
- ./gradlew :services:attendance-service:test
- ./gradlew :services:attendance-service:integrationTest
- ./gradlew :services:attendance-service:build

No real student data, evidence files or credentials belong in source code or tests.
