# MPC-497: evidencias locales de People Service

## Alcance y procedencia

Esta entrega reúne las pruebas JUnit, pruebas de integración con Testcontainers,
casos negativos entre instituciones y controles de privacidad y contratos de PEO.
Los resultados de la tabla son **reportados y confirmados por la persona ejecutora**;
este documento no constituye una nueva ejecución ni sustituye los informes XML y HTML.
Los fixtures utilizados para estas comprobaciones son sintéticos.

La evidencia corresponde a validaciones locales de la rama de trabajo. El código y
este documento deben quedar versionados y la evidencia debe adjuntarse a la tarea
padre; la vinculación de los informes y la revisión externa siguen pendientes.

## Trazabilidad de aceptación

| Requisito de MPC-497 | Evidencia y estado |
| --- | --- |
| Pruebas JUnit | 58 aprobadas, ninguna fallida ni omitida; informes de `test`. |
| PostgreSQL y Kafka con Testcontainers | 35 pruebas de integración aprobadas, ninguna fallida ni omitida; informes de `integrationTest`. |
| Negativos entre instituciones | Lecturas y modificaciones de personas, perfiles y vínculos, RLS y rol autenticado; suites indicadas abajo. |
| Código versionado | MPC-495 y MPC-496 se reportan con commits; verificar el versionado de MPC-497 y asociarlo a la tarea padre. |
| Evidencia en tarea padre | Consolidación local preparada; adjuntar informes y resultados a la tarea padre sigue pendiente. |
| Revisión externa | Pendiente; los resultados locales no equivalen a aprobación externa. |
| Ausencia de secretos y datos reales de menores | Fixtures sintéticos y escaneo inicial reportado como exitoso; escaneo definitivo de archivos preparados y revisión externa pendientes. |
| Límites de otros módulos | Los contratos, el Outbox compartido y los consumidores externos no se consideran modificados ni validados por estas pruebas. |

## Matriz de pruebas y controles

Las rutas de fuentes son relativas a `services/people-service/`. Los comandos se
ejecutan desde la raíz del repositorio. El resultado global reportado es **93
pruebas aprobadas: 58 unitarias y 35 de integración; 0 fallidas y 0 omitidas**.

| Área | Evidencia | Resultado reportado | Comando reproducible |
| --- | --- | --- | --- |
| Dominio, perfiles y vínculos | `src/test/java/ec/edu/mentora/peo/ModeloPersonasTest.java`, `PerfilesDomainTest.java`, `VinculoDomainTest.java` | Incluidas en las 58 unitarias. | `.\gradlew.bat :services:people-service:test` |
| Restricciones PostgreSQL y concurrencia | `src/integrationTest/java/ec/edu/mentora/peo/RestriccionesPerfilesIT.java`, `RestriccionesVinculosIT.java` | Incluidas en las 35 integraciones. | `.\gradlew.bat :services:people-service:integrationTest --tests "ec.edu.mentora.peo.RestriccionesPerfilesIT" --tests "ec.edu.mentora.peo.RestriccionesVinculosIT"` |
| Aislamiento y accesos | `PersonasApiIT.java`, `AislamientoPerfilesVinculosApiIT.java`, `SqlAislamientoRlsIT.java`, `VinculoAislamientoRlsIT.java`; `JwtPeoConfigTest.java`, `TenantContextFilterTest.java`, `AutorizacionOperacionesApiTest.java` | Pruebas locales de aislamiento, firma y autorización reportadas como aprobadas; los casos HTTP usan autenticación JWT simulada. | `.\gradlew.bat :services:people-service:integrationTest --tests "ec.edu.mentora.peo.AislamientoPerfilesVinculosApiIT" --tests "ec.edu.mentora.peo.PersonasApiIT" --tests "ec.edu.mentora.peo.SqlAislamientoRlsIT" --tests "ec.edu.mentora.peo.VinculoAislamientoRlsIT"` |
| Privacidad HTTP y logs propios | `src/test/java/ec/edu/mentora/peo/PrivacidadRespuestasApiTest.java`, `PrivacidadErrorInesperadoTest.java`, `RespuestaPersonasApiTest.java`, `RelayKafkaPeoTest.java` | Incluidas en las unitarias reportadas. | `.\gradlew.bat :services:people-service:test --tests "ec.edu.mentora.peo.PrivacidadRespuestasApiTest" --tests "ec.edu.mentora.peo.PrivacidadErrorInesperadoTest" --tests "ec.edu.mentora.peo.RespuestaPersonasApiTest" --tests "ec.edu.mentora.peo.RelayKafkaPeoTest"` |
| Outbox y consumidor simulado | `AtomicidadComandosPeoIT.java`, `ReservaOutboxIT.java`, `PublicacionOutboxIT.java`, `ConsumidorSimuladoPeoIT.java` en `src/integrationTest/java/ec/edu/mentora/peo/` | Atomicidad, reservas, reintentos y deduplicación local reportados como aprobados. | `.\gradlew.bat :services:people-service:integrationTest` |
| OpenAPI | `libs/contracts/openapi/people-service.yaml`, `ContratoPersonasApiTest.java`, configuración `.github/redocly.yaml` | Validación Redocly de PEO aprobada. | `npx --yes "@redocly/cli@2.89.0" lint --config .github/redocly.yaml libs/contracts/openapi/people-service.yaml` |
| Avro | `src/test/avro/validar_eventos_peo.py`, `ValidacionAvroPeoPrueba.java`, `libs/contracts/avro/mp.b.persona.v1.avdl` | Validación del Módulo B y `verificarContratoAvroPeo` reportadas como aprobadas; evolución probada con escenarios sintéticos. | `.\gradlew.bat :services:people-service:verificarContratoAvroPeo "-PavroToolsJar=$avroTools" -PpythonExecutable=python` |
| Contratos generales | `libs/contracts/build.gradle.kts` y validadores del repositorio | `:libs:contracts:check` aprobado en Ubuntu WSL 2. | `./gradlew :libs:contracts:check -PpythonExecutable=python3` |
| Build y análisis estático | Convenciones de `build-logic`; informes de PEO | Build, Spotless, Checkstyle y SpotBugs reportados como aprobados. | `.\gradlew.bat :services:people-service:build :services:people-service:integrationTest :services:people-service:spotlessCheck :services:people-service:checkstyleIntegrationTest :services:people-service:spotbugsIntegrationTest` |

`$avroTools` debe contener la ruta local al JAR de Avro Tools. La validación Avro
requiere las dependencias Python documentadas en `libs/contracts/validation/module-b-compatibility.md`.
Testcontainers requiere Docker e imágenes PostgreSQL y Kafka accesibles.

## Cobertura y calidad

- JaCoCo de dominio reportado: **61/61 líneas, 100 %**, frente al mínimo de **80 %**.
- `ArquitecturaHexagonalTest` y `verify-quality-gates.py` reportados como aprobados.
- El build y las pruebas completas generan el informe JaCoCo mediante el finalizador
  configurado. Desde PowerShell, comprobar la puerta con:

```powershell
$env:PROYECTO = "people-service"
python .github/scripts/verify-quality-gates.py
```

Evidencias generadas, relativas al repositorio:

- `services/people-service/build/test-results/test/TEST-*.xml`
- `services/people-service/build/test-results/integrationTest/TEST-*.xml`
- `services/people-service/build/reports/tests/test/index.html`
- `services/people-service/build/reports/tests/integrationTest/index.html`
- `services/people-service/build/reports/jacoco/test/jacocoTestReport.xml`
- `services/people-service/build/reports/jacoco/test/html/index.html`
- `services/people-service/build/reports/checkstyle/` y `build/reports/spotbugs/`

Los informes deben corresponder a la misma revisión y ejecución completa; un
informe de una selección de pruebas no acredita el total de la suite.

## Evidencias reutilizadas y límites

- **MPC-495:** validación JWT y roles, tenant autenticado, pruebas negativas y
  protección de respuestas. La autenticación simulada de MockMvc no sustituye una
  validación del despliegue integrado ni la política de acceso directo.
- **MPC-496:** eventos mínimos, Outbox propio, atomicidad, reservas, reintentos y
  consumidor simulado con deduplicación. La entrega es al menos una vez; los
  duplicados tras un ACK siguen siendo posibles. La matriz de diferencias con
  consumidores está en `services/people-service/docs/compatibilidad-eventos-mpc-496.md`.
- **MPC-557:** `docs/contracts/mpc-575-module-b-trust.md`,
  `mpc-576-sensitive-data-encryption.md`, `mpc-577-outbox-atomicity.md` y
  `mpc-578-module-b-security-review.md` documentan evidencia histórica y sus
  límites. Sus resultados pertenecen a las revisiones que identifican esos archivos.
- **Seguridad y contratos externos:** quedan pendientes los acuerdos y pruebas de
  revocación y acceso directo, cifrado autenticado y ciclo de claves, permisos finos,
  envelope común, revisión de entidad y reconciliación con Identity, AUL, ATT y los
  demás consumidores. Los bytes recibidos no prueban autenticidad criptográfica.

## Secretos y revisión pendiente

Se reportan exitosos el `selftest` de Trivy 0.76.2 y el escaneo inicial de secretos.
El escaneo oficial `repo` considera archivos rastreados, no el historial ni archivos
nuevos aún no preparados. Después de preparar todos los archivos para la entrega,
ejecutar de nuevo y conservar el informe:

```powershell
$reportes = Join-Path $env:TEMP "mpc-497-reportes-secretos"
python .github/scripts/scan-security.py selftest
python .github/scripts/scan-security.py repo --reports $reportes
```

Además, revisar los archivos aún no rastreados antes de prepararlos y solicitar la
revisión externa de fixtures, ausencia de secretos y ausencia de datos reales de
menores. No incorporar valores sensibles a los informes o a la tarea padre.

Esta evidencia no afirma compatibilidad funcional con consumidores reales, seguridad
integral desplegada ni aprobación para QA o producción.
