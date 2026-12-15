# MPC-560: promoción QA 1/3

Base: `origin/qa` bb51386 (PR #107). Fuente: árbol `origin/dev` ed06540, sin mezclar ramas.
Los contratos B proceden de los PR #108, #109 y #114: OpenAPI PEO `a0477bb`, fachada ACA
`5252305`, Avro `37c4377`, reconciliación `219002b`, snapshot `2d111e8` y Protobuf ACA
`834a59f` / `a12513b`. La adaptación transaccional del outbox compartido procede de `230458f`
(integrada en PR #115).

Se añaden las definiciones y pruebas B; `libs/contracts/build.gradle.kts` conserva la fuente ATT
y añade ACA. Se incorpora el cambio transaccional de `libs/platform`, usando Spring JDBC. No se
modifican los contratos de Attendance ni la infraestructura o servicios A/C; tampoco se incluyen
servicios B, Terraform ni CD. Los archivos sin seguimiento anteriores no forman parte de la capa.

Diferencias deliberadas respecto de dev: se conserva `attendance_service.proto` de QA, incluidos
los comentarios de MPC-643; no se importa la configuración transversal ni las diferencias ajenas.
El validador `module-b-check.py` comprueba nueve operaciones de personas y 21 académicas, en lugar
de exigir nueve en total, porque el OpenAPI final incorpora la fachada académica. Se añade una
prueba del outbox y su dependencia Mockito solo para pruebas. La documentación histórica de
compatibilidad refleja su fecha y no certifica interoperabilidad actual o despliegue.

Esta capa se valida sin servicios B usando el árbol de QA y únicamente los cambios de esta promoción.
Los contratos candidatos no habilitan transporte, autorización ni consumidores; permanecen sujetos
a revisión de sus propietarios. La promoción de servicios y CD requiere PR posteriores.

## Archivos exactos de esta promoción

```text
docs/contracts/mpc-560-qa-promocion-1.md
docs/contracts/mpc-569-aca-estructura-historica.md
libs/contracts/avro/module-b-events.md
libs/contracts/avro/mp.aca.distributivo.v1.avdl
libs/contracts/avro/mp.aca.horario.v1.avdl
libs/contracts/avro/mp.aca.paralelo.v1.avdl
libs/contracts/avro/mp.aca.periodo.v1.avdl
libs/contracts/avro/mp.enr.matricula.v1.avdl
libs/contracts/avro/mp.peo.persona.v1.avdl
libs/contracts/build.gradle.kts
libs/contracts/identity/account-events-v1.md
libs/contracts/identity/person-registration-snapshot-v1.schema.json
libs/contracts/openapi/people-service-notes.md
libs/contracts/openapi/people-service-v2-candidate.yaml
libs/contracts/openapi/people-service.yaml
libs/contracts/proto/academic-service/v1/README.md
libs/contracts/proto/academic-service/v1/academic-service.proto
libs/contracts/src/test/java/ec/edu/mentora/contracts/AcademicContractTest.java
libs/contracts/validation/module-b-check.py
libs/contracts/validation/module-b-compatibility.md
libs/contracts/validation/test_mpc567_openapi.py
libs/contracts/validation/test_mpc569_snapshot.py
libs/platform/build.gradle.kts
libs/platform/src/main/java/ec/edu/mentora/platform/outbox/OutboxJdbc.java
libs/platform/src/test/java/ec/edu/mentora/platform/outbox/OutboxJdbcTransactionTest.java
```
