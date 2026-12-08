# Academic service gRPC contract candidate

This versioned candidate describes the existing ACA application ports integrated in `origin/dev` (26cb503) (MPC-498/499). It requires review with the service and Module A owners before implementation or publication. `people-service` remains the Module B REST facade. Communication across modules remains asynchronous. No server, client, interception, authorization or persistence behavior is implemented by this file.

| RPC | ACA input port and behavior |
| --- | --- |
| CreatePeriod / GetPeriod / ListPeriods | `CrearPeriodoUseCase`, `ConsultarPeriodosUseCase` |
| UpdatePeriod / ActivatePeriod | `ActualizarPeriodoUseCase`, `ActivarPeriodoUseCase` |
| CreateLevel / ListLevels / UpdateLevel | `CrearNivelUseCase`, `ConsultarNivelesUseCase`, `ActualizarNivelUseCase` |
| CreateCourse / GetCourse / ListCourses / UpdateCourse | `CrearCursoUseCase`, `ConsultarCursosUseCase`, `ActualizarCursoUseCase` |
| CreateGroup / GetGroup / ListGroups | `CrearGrupoUseCase`, `ConsultarGruposUseCase` |
| UpdateCapacity | `ActualizarCupoUseCase` |
| GetAcademicStructure | `ConsultarEstructuraAcademicaUseCase` |

ListCourses and ListGroups select the existing filtered or unfiltered port method based on field presence. Lists and the complete structure are unpaged because the current ports are unpaged; pagination, limits and consistency across concurrent reads need agreement before exposing these RPCs. Capacity and occupancy are returned in Group. Capacity updates require `expected_version` even when zero. The domain stores a `long` version while the current `ActualizarCupoCommand` accepts `int`; an adapter must reject versions outside 0..2147483647 until the application port is widened. The persistence compare-and-set can still reject a stale version after a read.

Request UUIDs must parse as UUIDs, calendar dates must be valid ISO `YYYY-MM-DD`, dates must be ordered, codes and names nonblank, order and capacity positive, and state enums must be specified and recognized. Occupancy cannot exceed capacity. Map the four period states and three group states explicitly to ACA's existing Spanish enums; do not map unspecified or unknown values to a valid state. Validate these conditions at the boundary and retain domain validation. There is no request field for institution, identity or role.

## Authentication, context and errors

The future adapter must establish the caller's authenticated identity and authorized institution from a trusted verified context before setting `TenantContext` for the transaction, and clear it on completion. A client-provided tenant ID must never establish authorization. Propagate correlation using the shared correlation context after validating the transport metadata according to the agreed platform contract. The identity-tenant proposal describes `tid` and `roles` in validated JWTs, but inter-service credentials, delegation, exact metadata names, deadlines, role-to-permission mapping, revocation and correlation trust are not yet agreed. These require Module A coordination; this document does not define an authentication protocol.

Proposed status mapping, subject to the shared error contract:

| Condition | gRPC status |
| --- | --- |
| Malformed UUID/date, missing version, invalid value or domain input invariant | `INVALID_ARGUMENT` |
| Resource absent in the authenticated institution (`RecursoAcademicoNoEncontradoException`) | `NOT_FOUND` |
| Duplicate institutional code or other unique constraint | `ALREADY_EXISTS` |
| Disallowed state or institutional rule (`ConflictoAcademicoException` where not concurrent) | `FAILED_PRECONDITION` |
| Stale capacity version or concurrent period change (`ConflictoAcademicoException`) | `ABORTED` |
| Missing or invalid authenticated identity | `UNAUTHENTICATED` |
| Valid identity without required institution permission | `PERMISSION_DENIED` |
| Unexpected storage or server failure | `INTERNAL` |

`ConflictoAcademicoException` covers multiple causes in the current implementation. Adapters need typed distinctions before mapping reliably; they must not infer the status by parsing exception text. Storage constraint errors need safe classification. Error details must omit SQL, tokens, sensitive data and stack traces, and cross-tenant resource lookup must not reveal another institution's records.

## Compatibility and integration

The contract follows `libs/contracts/README.md`: `proto/<svc>/v1/<svc>.proto` and a versioned package. Field numbers are stable once accepted; remove fields only by reserving their numbers and names. Do not change their types or reuse numbers. Coordinate Buf lint/breaking checks, a pinned `protoc` and Java gRPC plugin, generated-code dependencies and registry integration under MPC-134/135 with their owners. The Gradle build and CI do not configure protobuf discovery or gRPC generation for this path; the candidate is not wired into a service build. All 17 RPCs lack gRPC server and client implementations, even where corresponding application ports exist. `java_multiple_files` generates message classes, while gRPC Java stubs also require the separate `protoc-gen-grpc-java` plugin.

Capacity reservation, release and compensation for ENR's enrollment saga require a separate agreed contract. No admission, enrollment, schedule or teacher-assignment RPC is included. The approved Module B catalog documents those boundaries, while the global architecture reconciliation and the ACA adapter remain pending.
