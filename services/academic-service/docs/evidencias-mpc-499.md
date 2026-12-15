# Evidencias MPC-499: gesti?n acad?mica y API gRPC

## Alcance y estado

MPC-499 aborda la gesti?n de estructura y cupos mediante una API con validaciones de periodos, capacidad y consistencia. Se implementaron los adaptadores gRPC candidatos sobre los casos de uso de ACA, ciclo de vida disponible, consultas paginadas, estructura consistente y controles de seguridad. No se implementaron matr?culas, admisiones, reservas distribuidas ni cierre de grupos abiertos.

El contrato sigue siendo **candidato** y requiere revisi?n con consumidores. El listener est? **deshabilitado por defecto**. La validaci?n reportada por el usuario no constituye aprobaci?n de despliegue ni de las pol?ticas externas.

## Arquitectura

La frontera Protobuf traduce peticiones y respuestas; los adaptadores invocan puertos de entrada, y los casos de uso mantienen las reglas y transacciones. Los puertos de salida y adaptadores JDBC aplican el acceso a PostgreSQL. La configuraci?n de seguridad no forma parte del dominio.

```mermaid
flowchart LR
    C[Cliente autorizado] -->|TLS y JWT| N[Listener Netty]
    N --> I[Interceptor: identidad y autorizaci?n]
    I --> G[Adaptadores gRPC y mappers]
    G --> T[TenantScope por llamada]
    T --> U[Puertos de entrada y casos de uso]
    U --> D[Dominio ACA]
    U --> P[Puertos de persistencia]
    P --> J[Adaptadores JDBC y TenantJdbc]
    J --> DB[(PostgreSQL: RLS y claves por tenant)]
    G --> H[Cursores HMAC]
    I --> W[JWKS HTTPS]
    I --> A[Pol?tica externa de autorizaci?n]
```

El servicio de salud gRPC tambi?n pasa por el interceptor. El listener usa por defecto `127.0.0.1:9091` cuando est? habilitado; host y puerto son configurables. La habilitaci?n requiere certificados TLS, configuraci?n JWT, clave HMAC y una implementaci?n de `PoliticaAutorizacionAcademica`.

## Matriz de RPC

| RPC | Puerto / comportamiento principal |
| --- | --- |
| CreatePeriod | `CrearPeriodoUseCase` |
| GetPeriod | `ConsultarPeriodosUseCase.consultar` |
| ListPeriods | `ConsultarPeriodosUseCase.pagina` |
| UpdatePeriod | `ActualizarPeriodoUseCase`, versi?n esperada |
| ActivatePeriod | `ActivarPeriodoUseCase`, versi?n esperada |
| ClosePeriod | `CerrarPeriodoUseCase`, versi?n esperada |
| CancelPeriod | `AnularPeriodoUseCase`, versi?n esperada |
| CreateLevel | `CrearNivelUseCase` |
| ListLevels | `ConsultarNivelesUseCase.pagina` |
| UpdateLevel | `ActualizarNivelUseCase` |
| CreateCourse | `CrearCursoUseCase` |
| GetCourse | `ConsultarCursosUseCase.consultar` |
| ListCourses | `ConsultarCursosUseCase`, filtro opcional por nivel |
| UpdateCourse | `ActualizarCursoUseCase` |
| CreateGroup | `CrearGrupoUseCase` |
| GetGroup | `ConsultarGruposUseCase.consultar` |
| ListGroups | `ConsultarGruposUseCase`, filtro opcional por periodo |
| OpenGroup | `AbrirGrupoUseCase`, versi?n esperada |
| CloseGroup | `CerrarGrupoUseCase`, versi?n esperada |
| UpdateCapacity | `ActualizarCupoUseCase`, versi?n esperada |
| GetAcademicStructure | `ConsultarEstructuraAcademicaUseCase` |

La prueba `RpcAcademicosPostgresIT` recorre los 21 RPC sobre PostgreSQL y TLS con credenciales de prueba. La integraci?n `JwtJwksPostgresIT` utiliza el decodificador e interceptor reales con JWKS HTTPS local y llamadas de negocio; no representa una pol?tica de producci?n.

## Ciclo de vida y concurrencia

- Un periodo planificado puede activarse o anularse; uno activo puede cerrarse. El cierre y la anulaci?n rechazan paralelos operativos. No hay reapertura ni cambios en cascada.
- Un grupo planificado puede abrirse en un periodo activo con nivel y curso activos. El cierre implementado admite ?nicamente un grupo planificado sin ocupaci?n en periodo vigente. **Cerrar grupos abiertos queda pendiente de coordinaci?n con ENR**; ocupaci?n cero no demuestra ausencia de reservas o matr?culas externas.
- La capacidad no se modifica en grupos cerrados ni periodos cerrados o anulados; se mantiene positiva y no inferior a la ocupaci?n.
- Periodos y grupos usan versi?n `long`; las operaciones versionadas requieren presencia de `expected_version`, incluyendo cuando vale cero. Las escrituras condicionadas detectan versiones obsoletas. Los bloqueos entre entidades siguen el orden periodo ? nivel ? curso ? grupo cuando corresponde, con transacciones cortas.
- Se conservan las invariantes de MPC-498 para desactivaci?n de niveles y cursos y los registros hist?ricos. No se implementan reservas de ENR ni decisiones de ADM.

## Paginaci?n y estructura

Los cuatro listados usan keyset por UUID ascendente dentro del tenant; los filtros se aplican antes de paginar. `page_size` cero usa 50 y el m?ximo es 200; valores negativos o superiores se rechazan. El SQL est? acotado a tama?o m?s uno y no calcula `COUNT(*)`. Cursos y grupos conservan sus filtros opcionales. Los l?mites son **provisionales** y requieren revisi?n seg?n carga y consumidores.

Cada p?gina es una consulta independiente: inserciones o eliminaciones entre solicitudes pueden afectar p?ginas posteriores; no se promete una instant?nea global. El token de continuaci?n est? protegido y ligado al contexto de la consulta.

`GetAcademicStructure` usa una transacci?n f?sica nueva, de solo lectura, con aislamiento `REPEATABLE READ`, compartida por sus consultas JDBC. El l?mite total configurable `aca.estructura.max-registros` tiene valor provisional 5000; excederlo produce un error expl?cito, sin truncar. `REQUIRES_NEW` puede necesitar otra conexi?n y no incluye cambios no confirmados de una transacci?n exterior.

## Seguridad y aislamiento

- El listener Netty exige TLS y configuraci?n externa; permanece desactivado salvo habilitaci?n expl?cita. El decodificador Nimbus comprueba firma con JWKS HTTPS, issuer, audience y vigencia. Se exigen `jti`, `sub`, `sid`, `roles`, `azp`, `idp`, `tid`, `iat` y `exp`, siguiendo provisionalmente PEO.
- El interceptor acepta el tenant derivado de la identidad verificada y la pol?tica externa; no utiliza un tenant facilitado como par?metro de negocio. La pol?tica debe autorizar m?todo, sujeto y pertenencia institucional. M?todos desconocidos se deniegan. La matriz concreta, identidad de servicio, delegaci?n y permisos **requieren acuerdo y revisi?n externa**; no hay pol?tica operativa aprobada en el repositorio.
- `TenantScope` instala el tenant durante el caso de uso y restaura el contexto anterior aun ante errores. RLS forzada, filtros expl?citos por tenant y claves compuestas de PostgreSQL preservan el aislamiento institucional; los detalles de roles y migraciones est?n en [evidencias MPC-498](evidencias-mpc-498.md).
- Los cursores HMAC-SHA256 incluyen versi?n de formato, tenant, tipo de consulta, filtro y ?ltimo UUID; el servidor compara la firma y rechaza modificaciones o contextos distintos. La clave Base64 es externa y debe contener al menos 32 bytes. La protecci?n aporta integridad, no confidencialidad ni caducidad; la rotaci?n de la ?nica clave invalida los cursores anteriores.
- Certificados, clave privada TLS, issuer, JWKS, audience y clave HMAC se suministran externamente. Su gesti?n, rotaci?n, confianza TLS y aprobaci?n de la pol?tica son dependencias operativas.

## Errores gRPC

| Condici?n | Estado |
| --- | --- |
| Entrada inv?lida, fecha o UUID inv?lido, versi?n ausente o cursor inv?lido | `INVALID_ARGUMENT` |
| Recurso inexistente en el tenant | `NOT_FOUND` |
| Duplicidad acad?mica | `ALREADY_EXISTS` |
| Estado incompatible o dependencias activas | `FAILED_PRECONDITION` |
| Versi?n obsoleta o cambio concurrente | `ABORTED` |
| Estructura por encima del l?mite | `RESOURCE_EXHAUSTED` |
| Identidad ausente o inv?lida | `UNAUTHENTICATED` |
| Operaci?n no autorizada | `PERMISSION_DENIED` |
| Error no clasificado | `INTERNAL` |

La clasificaci?n usa tipos de excepci?n y no interpreta sus mensajes; los detalles internos no se devuelven al cliente.

## Compatibilidad Protobuf y Buf

Se preservaron n?meros de campos existentes. `Period.version` es `int64` en el campo 7; `UpdatePeriodRequest.expected_version` es `optional int64` en el 6. `ActivatePeriod` usa un mensaje espec?fico: cambia la firma generada y los clientes anteriores no env?an la versi?n exigida. El cero es v?lido y la ausencia se distingue en campos opcionales; el `version` no opcional de la respuesta no distingue omisi?n antigua de cero.

`ListPeriods` y `ListLevels` cambian el tipo de solicitud y la API Java generada. Listados existentes agregan campos de paginaci?n sin reutilizar n?meros; ignorar `next_page_token` cambia el resultado funcional. Los cuatro RPC de ciclo de vida se a?adieron al candidato. La compatibilidad binaria parcial no implica compatibilidad de c?digo ni de comportamiento. Los consumidores externos y el orden de despliegue siguen sin confirmarse.

ACA todav?a no tiene una l?nea base Buf acordada: habilitarla requiere revisar los cambios incompatibles con los responsables del contrato, sin suprimir silenciosamente las comprobaciones. El README del candidato contiene afirmaciones hist?ricas desactualizadas sobre ausencia de servidor y cursores; debe reconciliarse antes de publicar el contrato estable.

## Evidencias de prueba y resultados

Resultados finales **confirmados por el usuario**:

| Control | Resultado |
| --- | --- |
| Pruebas unitarias | 53 aprobadas |
| Pruebas de integraci?n | 64 aprobadas |
| Total | 117 aprobadas; 0 fallidas; 0 omitidas |
| JaCoCo, l?neas del dominio | 96,05 %: 146 de 152 l?neas |
| Build ACA, contratos, ATT y AUL | Aprobado |
| Spotless, Checkstyle, SpotBugs, arquitectura y Quality Gates | Aprobados |

Entre las pruebas se incluyen `FronteraAcademicaGrpcTest`, `ServidorAcademicoGrpcTest`, `JwtCriptograficoTest`, `SeguridadJwtAcademicaTest`, `TlsGrpcTest`, `CursoresHmacAcademicosTest`, `TenantScopeGrpcTest`, `ArranqueSeguroGrpcTest`, `RpcAcademicosPostgresIT`, `AislamientoGrpcPostgresIT` y `JwtJwksPostgresIT`. Las pruebas de integraci?n utilizan PostgreSQL real con Testcontainers; las claves, certificados y pol?ticas de seguridad de prueba son temporales y no son credenciales de producci?n.

`JwtJwksPostgresIT` cambia temporalmente el contexto SSL y la f?brica HTTPS predeterminados de la JVM y los restaura al terminar. **No debe ejecutarse en paralelo con pruebas que dependan de esa configuraci?n global.** La restricci?n incluye paralelismo dentro del proceso de pruebas, no solamente workers de Gradle; verificar la configuraci?n del ejecutor al reproducirla.

## Comandos reproducibles

Desde la ra?z del monorepo, con Python accesible como `python`, JDK con `keytool` y Docker disponible para Testcontainers:

```powershell
.\gradlew.bat "-PpythonExecutable=python" :services:academic-service:test :services:academic-service:integrationTest --no-parallel --max-workers=1
.\gradlew.bat "-PpythonExecutable=python" :libs:contracts:build :services:academic-service:build :services:attendance-service:build :services:classroom-service:build --no-parallel --max-workers=1
.\gradlew.bat "-PpythonExecutable=python" :services:academic-service:jacocoTestReport
```

Para la prueba JWKS aislada:

```powershell
.\gradlew.bat "-PpythonExecutable=python" :services:academic-service:integrationTest --tests "ec.edu.mentora.aca.infrastructure.grpc.JwtJwksPostgresIT" --no-parallel --max-workers=1
```

Los comandos son instrucciones de reproducci?n; este documento no afirma que hayan sido ejecutados durante su elaboraci?n.

## Pendientes

- Revisar y aprobar la matriz de autorizaci?n, pertenencia institucional, identidad y delegaci?n con plataforma y consumidores; completar gesti?n segura de certificados y claves antes de habilitar el listener.
- Acordar compatibilidad contractual, l?nea base Buf y l?mites de paginaci?n con consumidores.
- Coordinar con ENR el cierre de grupos abiertos y cualquier reserva o matr?cula; no inferir su ausencia a partir de la ocupaci?n local.
- Completar el escaneo definitivo de secretos y la revisi?n externa. Mantener tambi?n visibles las dependencias de despliegue y propiedad hist?rica documentadas para MPC-498.
