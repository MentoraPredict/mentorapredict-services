# Attendance Service (ATT)

## Responsibility

Owns attendance sessions, explicit attendance records, absence rules and the absence-justification workflow. A missing attendance record is never interpreted as an absence. The service stores only the file identifier issued by the Module A file service; evidence bytes never enter ATT and ATT exposes no direct storage access.

## Internal gRPC API

ATT has no public REST API. classroom-service (AUL) publishes the public REST facade and delegates to ATT over the internal network using the contract in `libs/contracts/proto/attendance-service/v1/attendance_service.proto`.

| RPC | Purpose |
| --- | --- |
| OpenSession | Open the session of a classroom and date, or return the existing one |
| GetSession | Read one attendance session |
| CloseSession | Close a session; a repeated close is idempotent |
| RecordAttendance | Record an explicit attendance state for one student |
| CorrectAttendance | Correct a previously recorded attendance state with a version check |
| GetAttendance | Read one attendance record |
| ListSessionAttendance | List explicit records of a session |
| ListStudentAttendance | List a student's attendance history |
| ListClassroomAttendance | List attendance for a classroom |
| SyncRollCall | Reconcile a roll call received from classroom-service |
| RegisterRollCall | Register a roll call and its attendance states |
| GetAttendanceSummary | Read the attendance summary of a session |
| ListAttendanceSummaries | List attendance summaries |
| GetAttendanceRules | Read the tenant absence rules |
| UpdateAttendanceRules | Update the tenant absence rules |
| RequestJustification | Submit an absence justification with a file-service evidence identifier |
| GetJustification | Read one justification |
| ListJustifications | List the justifications visible to the actor |
| ApproveJustification | Approve a pending justification |
| RejectJustification | Reject a pending justification with a reason |

The legacy `CreateEvidenceUpload` and `CreateEvidenceDownload` RPCs stay in the contract marked deprecated so the Protobuf file remains compatible. ATT does not implement them and answers with `UNIMPLEMENTED`; callers must use the Module A file service.

The OpenAPI file `libs/contracts/openapi/attendance-service.yaml` is an internal composition fragment used to document the operations AUL exposes for ATT. It is not a deployed REST API.

## Authentication and authorization

The gRPC listener validates the bearer JWT carried in the call metadata. The shared identity contract defines sub as the actor identifier, tid as the active institution identifier, and REP/DOC as representative/teacher role codes. A tutor is a DOC with a separate assignment, not a separate TUT role. The tenant always comes from the validated tid claim; no request field can select an institution.

The service applies RBAC together with object-level rules on every operation: a teacher must be assigned to the classroom, a student must be enrolled in it, and a representative must be linked to the student. Inspectors, authorities and administrators have read-only institutional visibility and cannot decide a justification. The relationships come from a tenant-scoped local projection populated from an authorized module B contract; the unconfirmed represented_student_ids token claim is not used. When a required relationship or the tenant context is missing, the operation is denied (fail closed).

PostgreSQL applies forced row-level security using transaction-local app.tenant_id for every tenant-owned table, including the academic-relationship projection.

## Justification and evidence workflow

1. The representative uploads the evidence to the Module A file service and obtains a file identifier.
2. The representative submits a non-empty reason and that file identifier for an attendance record explicitly marked FALTA_INJUSTIFICADA.
3. ATT persists the identifier as-is. It does not validate content type, size or analysis state because no `mp.fil.*` contract exists in this repository.
4. A teacher or tutor approves or rejects the pending request. Approval atomically changes the attendance record to FALTA_JUSTIFICADA.
5. State transitions, audit rows and transactional outbox events are committed in the same database transaction.
6. Evidence is downloaded from the Module A file service; ATT neither proxies the bytes nor issues signed URLs.

## Events

JustificacionSolicitada, JustificacionAprobada and JustificacionRechazada are stored atomically in the transactional outbox. A shared outbox dispatcher publishes the justification lifecycle events to Kafka.

| Topic | Events |
| --- | --- |
| `mp.att.asistencia.v1` | SesionAbierta, AsistenciaRegistrada, SesionCerrada |
| `mp.att.justificacion.v1` | JustificacionSolicitada, JustificacionAprobada, JustificacionRechazada |

The payloads are the Avro contracts in `libs/contracts/avro/`. The CloudEvents envelope (including `tenantid`) is shared with Module A and is not part of the Avro payload. The only public OpenAPI facade remains AUL's.

## Configuration

| Variable | Purpose |
| --- | --- |
| DB_URL, DB_USER, DB_PASSWORD | Application database |
| DB_MIGRATION_URL, DB_MIGRATION_USER, DB_MIGRATION_PASSWORD | Flyway database role |
| JWT_ISSUER_URI | Trusted JWT issuer |
| JWT_JWK_SET_URI | Trusted issuer JWK set endpoint |
| JWT_AUDIENCE | Expected API audience in the access token |
| KAFKA_BOOTSTRAP_SERVERS | Kafka bootstrap servers |
| ATT_GRPC_PORT | Internal gRPC listener port |
| ATT_EVENTS_ENABLED | Enables the outbox relay scheduler |

## Verification

Run the service checks with:

- ./gradlew :services:attendance-service:spotlessApply
- ./gradlew :services:attendance-service:test
- ./gradlew :services:attendance-service:integrationTest
- ./gradlew :services:attendance-service:build

No real student data, evidence files or credentials belong in source code or tests.
