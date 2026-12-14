# Academic service gRPC contract candidate

This versioned candidate describes the current ACA application ports (MPC-498/499). It requires review with the service and Module A owners before implementation or publication. `people-service` remains the Module B REST facade. Communication across modules remains asynchronous. No server, client, interception, authorization or persistence behavior is implemented by this file.

| RPC | ACA input port and behavior |
| --- | --- |
| CreatePeriod / GetPeriod / ListPeriods | `CrearPeriodoUseCase`, `ConsultarPeriodosUseCase` |
| UpdatePeriod / ActivatePeriod | `ActualizarPeriodoUseCase`, `ActivarPeriodoUseCase` |
| ClosePeriod / CancelPeriod | `CerrarPeriodoUseCase`, `AnularPeriodoUseCase` |
| CreateLevel / ListLevels / UpdateLevel | `CrearNivelUseCase`, `ConsultarNivelesUseCase`, `ActualizarNivelUseCase` |
| CreateCourse / GetCourse / ListCourses / UpdateCourse | `CrearCursoUseCase`, `ConsultarCursosUseCase`, `ActualizarCursoUseCase` |
| CreateGroup / GetGroup / ListGroups | `CrearGrupoUseCase`, `ConsultarGruposUseCase` |
| OpenGroup / CloseGroup | `AbrirGrupoUseCase`, `CerrarGrupoUseCase` |
| UpdateCapacity | `ActualizarCupoUseCase` |
| GetAcademicStructure | `ConsultarEstructuraAcademicaUseCase` |

List RPCs accept `page_size` and `page_token`, and return `next_page_token`; zero size means 50 and the maximum is 200. Ordering is by UUID within the authorized tenant. Courses and groups preserve optional filters. Pagination is not a global snapshot across calls. Token encoding, integrity protection, key management and binding to format version, query, authenticated tenant, filters and last ID are pending the gRPC boundary and platform security agreement; these fields do not implement a working token. GetAcademicStructure uses a bounded repeatable-read snapshot.

Period and group versions use `int64` on the wire and Java `long`. UpdatePeriod, ActivatePeriod, UpdateCapacity and all four lifecycle requests require `expected_version` presence; zero is valid and negative values are invalid. ClosePeriod only closes an active period without operational groups; CancelPeriod only cancels a planned period without operational groups. OpenGroup requires a planned group, active period, active course and level, and valid capacity. CloseGroup currently only permits a planned group with zero occupancy in a current period; closing open groups remains pending coordination with ENR. No transition cascades or reopens records. `Period.version` is a non-optional proto3 scalar, so an omitted legacy field cannot be distinguished from zero.

Request UUIDs must parse as UUIDs, calendar dates must be valid ISO `YYYY-MM-DD`, dates must be ordered, codes and names nonblank, order and capacity positive, and state enums must be specified and recognized. Occupancy cannot exceed capacity. Map the four period states and three group states explicitly to ACA's existing Spanish enums; do not map unspecified or unknown values to a valid state. Validate these conditions at the boundary and retain domain validation. There is no request field for institution, identity or role.

## Authentication, context and errors

The future adapter must establish the caller's authenticated identity and authorized institution from a trusted verified context before setting `TenantContext` for the transaction, and clear it on completion. A client-provided tenant ID must never establish authorization. Propagate correlation using the shared correlation context after validating the transport metadata according to the agreed platform contract. The identity-tenant proposal describes `tid` and `roles` in validated JWTs, but inter-service credentials, delegation, exact metadata names, deadlines, role-to-permission mapping, revocation and correlation trust are not yet agreed. These require Module A coordination; this document does not define an authentication protocol.

Proposed status mapping, subject to the shared error contract:

| Condition | gRPC status |
| --- | --- |
| Malformed UUID/date, missing version, invalid value or domain input invariant | `INVALID_ARGUMENT` |
| Resource absent in the authenticated institution (`RecursoAcademicoNoEncontradoException`) | `NOT_FOUND` |
| `DuplicidadAcademicaException` | `ALREADY_EXISTS` |
| `DependenciasActivasException`, `EstadoAcademicoIncompatibleException`, `EstadoPeriodoIncompatibleException`, `EstadoGrupoIncompatibleException` | `FAILED_PRECONDITION` |
| `VersionPeriodoObsoletaException`, `VersionGrupoObsoletaException`, `CambioConcurrenteException` | `ABORTED` |
| `EstructuraAcademicaExcedeLimiteException` | `RESOURCE_EXHAUSTED` |
| Missing or invalid authenticated identity | `UNAUTHENTICATED` |
| Valid identity without required institution permission | `PERMISSION_DENIED` |
| Unexpected storage or server failure | `INTERNAL` |

The future adapter must classify by exception type, never exception text. Unrecognized `ConflictoAcademicoException` or storage errors require a safe `INTERNAL` fallback; absence of tenant context must be handled by authentication/authorization before application invocation. Error details must omit SQL, tokens, sensitive data and stack traces, and cross-tenant lookups must not reveal another institution's records.

## Compatibility and integration

The contract follows `libs/contracts/README.md`: `proto/<svc>/v1/<svc>.proto` and a versioned package. Field numbers are stable once accepted; remove fields only by reserving their numbers and names. Do not change their types or reuse numbers. The shared contracts Gradle build includes the ACA and ATT roots and uses the repository-pinned `protoc` and Java gRPC plugin to generate messages and stubs. The candidate remains unapproved and no ACA service consumes these generated stubs yet. ACA has no Buf module configuration; adding one to the existing CI discovery would compare the existing candidate against the base and flag the changed ActivatePeriod input type. Agree the compatibility baseline and intentional transition with contract owners before enabling that gate; do not silently suppress the breaking check. Registry integration under MPC-134/135 remains pending. All 21 RPCs lack gRPC server and client implementations, even where corresponding application ports exist. `java_multiple_files` generates message classes, while gRPC Java stubs also require the separate `protoc-gen-grpc-java` plugin.

Capacity reservation, release and compensation for ENR's enrollment saga require a separate agreed contract. No admission, enrollment, schedule or teacher-assignment RPC is included. The approved Module B catalog documents those boundaries, while the global architecture reconciliation and the ACA adapter remain pending.

## Compatibility of the MPC-499 candidate update

`Period.version` uses new field 7 and `UpdatePeriodRequest.expected_version` uses new field 6. Existing field numbers and enum states are unchanged. Adding fields is binary additive, but requiring a previously absent expected version is a behavioral change: an older caller cannot supply it. `ActivatePeriod` now uses `ActivatePeriodRequest` instead of `IdRequest`; although both use field 1 for the ID, the RPC descriptor and generated method signatures change, and an old caller omits the required expected version. Do not claim full wire, generated API, or functional compatibility. External clients have not been ruled out. The candidate requires consumer review and must not be published as stable until the compatibility and rollout decisions are agreed.

`Period.version` is a proto3 `int64` without presence; default zero from a response does not prove that an older server emitted the field. The client must not assume an old server implements optimistic period concurrency. Optional expected versions retain presence through binary serialization, including explicit zero. The contract tests exercise the generated ACA/ATT descriptors, presence and large `int64` round trips; their presence is not evidence that they were executed.


## MPC-499 pagination and lifecycle candidate

ListPeriods and ListLevels now take dedicated request messages instead of EmptyRequest: their RPC descriptor and generated Java APIs change. The old empty request has the same empty wire representation, but this does not guarantee compatibility. ListCourses and ListGroups add fields 2 and 3; list responses add field 2. Existing field numbers remain unchanged. Adding lifecycle RPCs is additive on the wire, but generated service implementations must handle the new methods. Returning only the first page changes behavior for legacy callers that do not follow tokens. Contract consumers and deployment sequencing remain unconfirmed; the candidate is not approved as stable. The lifecycle requests require explicit version presence. Token security and error translation are design commitments only, not an implemented gRPC server.
