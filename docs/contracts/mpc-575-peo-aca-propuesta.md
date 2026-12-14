# MPC-575: propuesta de delegación PEO–ACA

Estado: propuesta para revisión de Identity, Plataforma y módulo B; no autoriza acceso.
La fachada REST y el cliente gRPC de PEO permanecen deshabilitados por defecto y
`AcademicoController` conserva `denyAll`. ACA no arranca su frontera gRPC sin
una política suministrada. `academiaCredentials` y `PoliticaAutorizacionAcademica`
son los puntos de extensión existentes; no hay implementación de delegación aprobada.

## Identidad y confianza

PEO valida firma, issuer configurado, audiencia, tiempos y presencia de claims,
incluido `exp`; obtiene `tid` del JWT autenticado. ACA valida firma, issuer y
audiencia configurados, tiempos y claims, obtiene `sub`, roles y `tid` del JWT y
consulta la política por método. Ambos requieren `jti`, `sub`, `sid`, `roles`,
`azp`, `idp`, `tid`, `iat` y `exp`. ACA exige issuer y JWKS HTTPS; PEO admite un
solo issuer configurado. La coincidencia de issuer, claves y audiencia depende de
la configuración y del emisor: no está garantizada entre servicios. El contrato
del authorizer usa `mentora-api`; eso no establece una audiencia interna ACA.

Propuesta mínima: acordar identidad de PEO, autenticación de servicio, audiencia
ACA, propagación verificable del sujeto y tenant, duración y revocación; después
implementar `academiaCredentials` y una política que deniegue métodos no listados.
ACA debe validar las credenciales y vincular sujeto y tenant autorizados antes de
abrir `TenantScope`. No confiar en metadatos de tenant del cliente. La alternativa
de reenviar el token del usuario requiere aprobación explícita de delegación y
audiencia compatible; un token `mentora-api` no demuestra por sí mismo ambas.
El TLS existente autentica al servidor; una identidad de cliente requiere acuerdo
y configuración adicionales. No se propone crear ni emitir tokens en esta fase.

El authorizer tiene contrato aprobado por Identity, pero su despliegue no está
demostrado; ADR-0038 sigue propuesto. Deben resolverse acceso directo, publicación
y frescura de revocaciones y estado institucional. El catálogo de permisos y la
revisión de roles para módulo B siguen pendientes; los roles PEO de personas no
conceden operaciones académicas.

Identity emite RS256 con `kid`, `aud=mentora-api` por defecto, duración de 300
segundos y `tid` igual a la institución del grant; `/oauth2/jwks` publica las
claves públicas. En Compose el issuer local de Identity usa HTTP y PEO conserva
por defecto el issuer de Keycloak: hay que configurar issuer y JWKS exactos. ACA
exige HTTPS para ambos y, por tanto, no admite directamente ese issuer local HTTP.
El authorizer compara `tid` con la instalación; PEO y ACA solo comprueban que
sea un UUID, por lo que el acceso directo no reproduce esa comprobación ni las
consultas de revocación y estado institucional del authorizer. No se presupone
que el authorizer esté desplegado ni que sustituya la autorización de ACA.

Classroom reenvía el bearer por gRPC y Attendance lo valida de nuevo. Su cliente
usa plaintext y sus audiencias predeterminadas son `classroom-service` y
`attendance-service`, no `mentora-api`. Es un precedente técnico específico,
no una aprobación de delegación PEO–ACA ni una solución compatible por defecto.
Las pruebas añadidas usan tokens sintéticos con forma de Identity y claves
efímeras; no ejecutan el emisor ni el endpoint JWKS reales de Identity.

## Preparación local de la frontera

`PoliticaLocalPeoAcaIT` vive exclusivamente en `academic-service/src/integrationTest`:
no registra perfiles ni beans de producción y no puede activarse mediante
configuración QA/PROD. Usa claves y JWT sintéticos, JWKS HTTPS local, el decoder
e interceptor ACA existentes, gRPC con TLS y PostgreSQL de pruebas. La política
solo admite dos tenants de fixture, el sujeto sintético y dos métodos concretos;
comprueba permiso concedido, denegación por rol o tenant y aislamiento entre
instituciones. Los nombres de roles son datos de fixture, no roles del contrato.

`verification/mpc575` prepara un arnés HTTPS exclusivamente de pruebas que usa
el decoder PEO, el método del controlador y `AcademiaGrpcAdapter` reales contra
la frontera ACA con TLS y PostgreSQL. El arnés despacha directamente al método
del controlador con una política sintética; no arranca el servidor MVC ni el
proxy de seguridad de PEO y por tanto no valida el filtro ni `denyAll` del
despliegue real. Reenvía el JWT sintético solo en este fixture, con la misma
audiencia explícita para ambos decoders; esto no aprueba delegación productiva.
El módulo de verificación está separado para no crear dependencias entre servicios.
El controlador productivo mantiene `denyAll`. La ejecución requiere JDK y Docker
para PostgreSQL de Testcontainers:

```powershell
.\gradlew.bat :services:academic-service:integrationTest --tests "*PoliticaLocalPeoAcaIT"
.\gradlew.bat :verification:mpc575:test --tests "*PeoAcaHttpsIT"
```

## Matriz propuesta, pendiente de aprobación

Las categorías siguientes son capacidades descriptivas, no códigos de permiso
existentes ni asignaciones a roles. Cada operación continúa denegada. Los dueños
deben aprobar códigos, actores, alcance y distinción entre lectura y cambios.

| Operación REST | Método gRPC | Capacidad propuesta |
| --- | --- | --- |
| listarPeriodosAcademicos | ListPeriods | Leer periodos |
| obtenerPeriodoAcademico | GetPeriod | Leer periodos |
| crearPeriodoAcademico | CreatePeriod | Gestionar periodos |
| actualizarPeriodoAcademico | UpdatePeriod | Gestionar periodos |
| activarPeriodoAcademico | ActivatePeriod | Cambiar estado de periodos |
| cerrarPeriodoAcademico | ClosePeriod | Cambiar estado de periodos |
| anularPeriodoAcademico | CancelPeriod | Cambiar estado de periodos |
| listarNivelesAcademicos | ListLevels | Leer niveles |
| crearNivelAcademico | CreateLevel | Gestionar niveles |
| actualizarNivelAcademico | UpdateLevel | Gestionar niveles |
| listarCursosAcademicos | ListCourses | Leer cursos |
| obtenerCursoAcademico | GetCourse | Leer cursos |
| crearCursoAcademico | CreateCourse | Gestionar cursos |
| actualizarCursoAcademico | UpdateCourse | Gestionar cursos |
| listarParalelosAcademicos | ListGroups | Leer paralelos |
| obtenerParaleloAcademico | GetGroup | Leer paralelos |
| crearParaleloAcademico | CreateGroup | Gestionar paralelos |
| abrirParaleloAcademico | OpenGroup | Cambiar estado de paralelos |
| cerrarParaleloAcademico | CloseGroup | Cambiar estado de paralelos |
| actualizarCupoAcademico | UpdateCapacity | Gestionar cupo |
| consultarEstructuraAcademica | GetAcademicStructure | Leer estructura académica |

Antes de habilitar, verificar emisor y audiencia reales, `exp` ausente y vencido,
firma, sujeto y tenant inválidos, rechazo de permisos y métodos no listados,
aislamiento entre tenants y recorrido completo de despliegue. Las pruebas locales
de MPC-575 no demuestran el recorrido Gateway–Identity–PEO–ACA.
