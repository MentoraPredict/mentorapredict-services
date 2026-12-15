# MPC-555 ? Cierre t?cnico parcial

Fecha de revisi?n: 14/12/2026, America/Guayaquil. Este documento recoge resultados locales y confirmaciones comunicadas por el usuario; no acredita un despliegue ni una integraci?n entre servicios en un ambiente real. No se ejecutaron pruebas ni herramientas de compilaci?n durante esta revisi?n. Los reportes no acreditan por s? solos el commit o la imagen exactos.

## Alcance y entregables

- **MPC-567 ? contrato REST:** [OpenAPI PEO](../../../libs/contracts/openapi/people-service.yaml) conserva personas y a?ade 21 operaciones propuestas bajo `/v1/academico` para per?odos, niveles, cursos, paralelos, cupos y estructura. Incluye paginaci?n por token, versiones esperadas, validaciones, errores y ejemplos. Las [notas](../../../libs/contracts/openapi/people-service-notes.md) registran decisiones pendientes y compatibilidad.
- **MPC-568 ? puerto y cliente:** [AcademiaPort](../src/main/java/ec/edu/mentora/peo/application/port/out/AcademiaPort.java) y [adaptador gRPC](../src/main/java/ec/edu/mentora/peo/infrastructure/academia/AcademiaGrpcAdapter.java) cubren los 21 RPC candidatos de [ACA](../../../libs/contracts/proto/academic-service/v1/academic-service.proto). Mantienen tokens, presencia de versiones, plazos, TLS y errores sanitizados. El cliente est? deshabilitado por defecto y requiere credenciales externas acordadas.
- **MPC-569 ? eventos:** el [esquema JSON candidato](../../../libs/contracts/identity/person-registration-snapshot-v1.schema.json) describe el snapshot PEO que Identity espera, sin cambiar los Avro vigentes. El [inventario](../../../libs/contracts/avro/module-b-events.md) documenta discrepancias PEO?Identity, PEO?Classroom y ACA?Classroom. El esquema no implementa el productor ni habilita relays.
- **MPC-570 ? fachada:** [controlador](../src/main/java/ec/edu/mentora/peo/interfaces/AcademicoController.java), mapeador y manejador de errores conectan el contrato al puerto sin duplicar reglas acad?micas. La fachada est? deshabilitada por defecto; incluso habilitada conserva `denyAll` hasta la aprobaci?n de permisos. Las rutas preexistentes de personas se conservan.

## Evidencia de verificaci?n disponible

El usuario confirm? que **Spotless, compilaci?n, pruebas, controles de calidad y Quality Gates pasaron**. Esa confirmaci?n no se atribuye aqu? a una ejecuci?n CI ni a un identificador de versi?n espec?fico.

| Evidencia local | Resultado observado |
| --- | --- |
| `build/test-results/test/TEST-*.xml` | 23 suites, **66 pruebas**, 0 fallos, 0 errores, 0 omitidas. Incluye 3 de controlador acad?mico, 1 de seguridad acad?mica y 4 del cliente gRPC. |
| `build/test-results/integrationTest/TEST-*.xml` | 17 suites, **35 pruebas**, 0 fallos, 0 errores, 0 omitidas. No equivalen a E2E real PEO?ACA. |
| `build/reports/checkstyle/{main,test,integrationTest}.xml` | Sin incidencias registradas en los tres reportes. |
| `build/reports/jacoco/test/jacocoTestReport.xml` | Dominio `ec/edu/mentora/peo/domain`: **61/61 l?neas, 100 %**. Total del reporte: 646/2393 l?neas, **27,00 %**. La m?trica de dominio es la que comprueba el gate del repositorio; el total cubre todas las clases incluidas en ese XML. |
| `libs/contracts/validation/test_mpc569_snapshot.py` | Se observaron **4 pruebas aprobadas** durante MPC-569; es evidencia de validaci?n local del contrato, no de Kafka. |

Los XML observados tienen fecha de archivo 14/12/2026: pruebas y Checkstyle alrededor de 01:31, integraci?n y JaCoCo alrededor de 01:32, hora local del entorno. Son fotograf?as locales; no demuestran el estado actual de una rama remota, un entorno o una imagen. La cobertura del reporte `test` no implica cobertura de integraci?n o E2E.

**Trivy: pendiente; no se declara aprobado.** No se dispone aqu? de evidencia de escaneo de imagen ni de su resultado.

## Bloqueantes y trabajo pendiente

1. **MPC-557:** acordar y validar identidad de servicio, delegaci?n de JWT, audiencia, membres?a de tenant y matriz m?todo?permiso; implementar pol?tica de autorizaci?n ACA y proveedor `academiaCredentials` revisados. Mantener denegada la fachada hasta entonces.
2. **Contratos y conectividad:** aprobar el OpenAPI/proto candidatos y sus cambios de compatibilidad; configurar red privada, TLS y confianza, secretos, PostgreSQL, roles, Flyway y RLS en los entornos objetivo. La presencia de c?digo o pruebas in-process no demuestra conectividad ni autorizaci?n reales.
3. **Eventos:** PEO todav?a no produce `PersonaRegistroActualizado` con revisi?n monot?nica, estado de registro acordado, clave y envelope requeridos por Identity. Faltan outbox at?mico, productor, backfill y coordinaci?n de offsets/consumidores. Classroom espera otro t?pico y datos diferentes; los candidatos ACA difieren de sus contratos vigentes. Mantener los relays sujetos a sus configuraciones y acuerdos; este cierre no los habilita ni acredita entrega.
4. **E2E real PEO?ACA:** comprobar las 21 rutas con credenciales y TLS aprobados, usuarios y tenants reales de prueba, acceso denegado entre tenants, paginaci?n, versiones concurrentes, errores, deadlines y recuperaci?n. Confirmar migraciones y estado operativo en QA antes de cualquier promoci?n.
5. Ejecutar y revisar Trivy sobre las im?genes que efectivamente se pretenda promover, junto con las dem?s evidencias de despliegue y aprobaci?n correspondientes.
