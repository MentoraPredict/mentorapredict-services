# Evidencias MPC-500: eventos acad?micos y Outbox

## Alcance y estado

MPC-500 prepara la publicaci?n de cambios acad?micos hacia otros m?dulos. ACA registra cuatro eventos de integraci?n candidatos en un Outbox transaccional y dispone de un relay Kafka. **La publicaci?n permanece deshabilitada por defecto**. Los contratos, topics y necesidades de ADM, ENR y AUL requieren acuerdo; no se implementaron consumidores en esta actividad ni se afirma compatibilidad con ellos.

## Eventos candidatos

| Evento | Operaci?n ACA | Datos del payload |
| --- | --- | --- |
| `PeriodoActivado` | Activar un periodo | Fechas de inicio y fin, estado |
| `PeriodoCerrado` | Cerrar un periodo | Estado |
| `ParaleloCreado` | Crear un grupo o paralelo | IDs de periodo y curso, c?digo, capacidad |
| `CapacidadActualizada` | Actualizar la capacidad de un grupo | Capacidad y ocupaci?n |

El envelope provisional contiene `id` estable, `tenantId`, `type`, `aggregateType`, `aggregateId`, `aggregateVersion`, `schemaVersion`, `time`, `data` y `correlationId` cuando existe. Las versiones proceden de los agregados de periodo y grupo; pueden tener saltos porque no todas sus modificaciones generan eventos.

El [IDL candidato](contracts/aca-eventos-candidatos-v1.avdl) y el [protocolo generado](contracts/aca-eventos-candidatos-v1.avpr) usan un namespace candidato distinto y no sustituyen los Avro activos. El IDL fue validado sint?cticamente con Avro Tools; el usuario confirm? que `ContratoEventosKafkaIT` pas?. Esta prueba recibe los cuatro eventos de PostgreSQL y Kafka y adapta `data`, seg?n `type`, a un registro Avro antes de validar el modelo. Tambi?n comprueba campos y tipos en casos negativos.

**El transporte es JSON provisional, no Avro binario.** El objeto `data` enviado no utiliza el envoltorio de rama de la codificaci?n JSON est?ndar de una uni?n Avro; la adaptaci?n de la prueba no acredita compatibilidad de cable. Los contratos activos y listeners JSON existentes de AUL requieren reconciliaci?n: algunos campos esperados no est?n en el dominio ACA. No se inventaron atributos para satisfacerlos.

## Flujo de publicaci?n

```mermaid
flowchart LR
    A[Operaci?n ACA] --> B[Transacci?n PostgreSQL]
    B --> C[Cambio acad?mico]
    B --> O[Inserci?n Outbox]
    C --> K[Commit conjunto]
    O --> K
    K --> R[Reserva por tenant y agregado]
    R -->|commit de reserva| P[Env?o Kafka fuera de transacci?n]
    P -->|ACK| M[Marcar publicado con token vigente]
    P -->|fallo o timeout| F[Reintento posterior]
    F --> R
    M --> Q[Consumidores: acuerdos pendientes]
```

## Persistencia y atomicidad

La migraci?n com?n `V5__crear_outbox_academico.sql` crea `aca_outbox`, con clave primaria `(tenant_id, event_id)`, unicidad `(tenant_id, aggregate_type, aggregate_id, aggregate_version)`, restricciones de tipos, versiones, intentos y payload JSON, e ?ndice de pendientes. `event_id` se genera al insertar y permanece estable mientras la fila se reintenta. No se modifica el Outbox compartido afectado por MPC-577.

El puerto `EventosAcademicosPort` y `OutboxAcademicoJdbcAdapter` registran los eventos desde las cuatro operaciones seleccionadas. El adaptador usa `JdbcTemplate` y exige una transacci?n existente (`MANDATORY`): el cambio acad?mico y la inserci?n participan en la misma transacci?n. Las pruebas preparadas cubren commit, rollback, colisi?n de inserci?n y concurrencia. El evento no se publica dentro de la transacci?n de negocio.

`aca_outbox` mantiene RLS habilitada y forzada, con pol?ticas de lectura y escritura por `app.tenant_id`. V5 concede a `aca_app` `SELECT` e `INSERT`; V6 concede `UPDATE` ?nicamente sobre columnas de reserva, reintento y publicaci?n. El relay establece el tenant para sus transacciones y depende de una fuente confiable de instituciones; no obtiene acceso global a trav?s de la tabla.

La migraci?n com?n `V6__reservas_outbox_academico.sql` incorpora token y vencimiento de reserva, fecha de reintento, restricci?n de coherencia de la reserva e ?ndice parcial por agregado pendiente. Las dos rutas Flyway conservan V1?V4 y deben seleccionar una sola ra?z hist?rica o fresh junto con `aca-common`. Las pruebas de migraci?n cubren las rutas y el historial; los requisitos de propiedad hist?rica siguen en [MPC-498](evidencias-mpc-498.md).

## Relay, ACK y garant?as

El relay recorre los tenants suministrados, reserva mediante `FOR UPDATE SKIP LOCKED` el evento pendiente m?s antiguo por versi?n de cada agregado y confirma esa reserva en una transacci?n corta. Publica fuera de la transacci?n con clave Kafka `tenant:tipo:agregado`. Espera hasta 10 segundos por el resultado del env?o y marca publicado solamente tras ACK y si el token sigue vigente. Ante fallo o timeout programa un reintento; reservas vencidas pueden recuperarse y sus confirmaciones obsoletas se rechazan. La reserva usada por el relay dura 120 segundos y el reintento por fallo se programa a 30 segundos.

La entrega es **al menos una vez**: puede haber duplicados con el mismo `eventId`, por ejemplo si ocurre una ca?da despu?s del ACK y antes del marcado. La prueba de ese caso **simula** la interrupci?n dejando la fila sin confirmar; no mata un proceso. Un worker con reserva vencida todav?a puede realizar un env?o tard?o. Por ello no se garantiza orden estricto ni exactly-once; fencing y deduplicaci?n de consumidores requieren dise?o y acuerdos externos.

`aca.events.relay-enabled` est? deshabilitado por defecto. Para habilitarlo se necesitan `aca.events.topic`, configuraci?n Kafka y un bean confiable `TenantsRelayAcademico`; no se suministra proveedor ni topic de producci?n. La frecuencia se configura mediante `aca.events.relay-delay-ms`. No habilitar publicaci?n externa hasta aprobar contratos, identidad de consumidores, topic, serializaci?n, ACL, deduplicaci?n y despliegue.

## Resultados confirmados

Resultados proporcionados por el usuario:

| Control | Resultado |
| --- | --- |
| Pruebas unitarias | 53 aprobadas |
| Pruebas de integraci?n | 77 aprobadas |
| Total | 130 aprobadas, 0 fallidas, 0 omitidas |
| Cobertura de l?neas del dominio | 96,05 %: 146 de 152 |
| Build, Spotless, Checkstyle, SpotBugs y Quality Gates | Aprobados |
| Avro Tools y `ContratoEventosKafkaIT` | Aprobados |

Las pruebas relevantes incluyen `OutboxAcademicoIT`, `OutboxConcurrenciaIT`, `MigracionesIT`, `MigracionHistoricaIT`, `ReservasAcademicasIT`, `RelayAcademicoKafkaIT`, `RelayRecuperacionKafkaIT` y `ContratoEventosKafkaIT`. Usan PostgreSQL real y, para los escenarios Kafka, un broker real mediante Testcontainers. La prueba de recuperaci?n cubre fallo y reintento, duplicados con ID estable, workers concurrentes y env?o tard?o simulado; no demuestra orden estricto.

## Reproducci?n

Desde la ra?z del monorepo, con JDK, Python accesible como `python` y Docker disponible para Testcontainers:

```powershell
.\gradlew.bat "-PpythonExecutable=python" :services:academic-service:integrationTest --tests "ec.edu.mentora.aca.OutboxAcademicoIT" --tests "ec.edu.mentora.aca.OutboxConcurrenciaIT" --tests "ec.edu.mentora.aca.MigracionesIT" --tests "ec.edu.mentora.aca.MigracionHistoricaIT" --tests "ec.edu.mentora.aca.infrastructure.outbox.ReservasAcademicasIT" --tests "ec.edu.mentora.aca.infrastructure.outbox.RelayAcademicoKafkaIT" --tests "ec.edu.mentora.aca.infrastructure.outbox.RelayRecuperacionKafkaIT" --tests "ec.edu.mentora.aca.infrastructure.outbox.ContratoEventosKafkaIT" --no-parallel --max-workers=1
.\gradlew.bat "-PpythonExecutable=python" :libs:contracts:build :services:academic-service:build :services:academic-service:integrationTest :services:academic-service:checkstyleIntegrationTest :services:academic-service:spotbugsIntegrationTest --no-parallel --max-workers=1
.\gradlew.bat "-PpythonExecutable=python" :services:academic-service:jacocoTestReport
```

Para reproducir la validaci?n del IDL, proporcionar una copia local de **Avro Tools 1.12.2** en la variable `$avroTools`:

```powershell
java -jar $avroTools idl services/academic-service/docs/contracts/aca-eventos-candidatos-v1.avdl "$env:TEMP/aca-eventos-mpc500.avpr"
```

El comando genera un protocolo temporal; comparar su contenido estructural con el `.avpr` candidato cuando cambie el IDL. Si se ejecuta la suite completa, `JwtJwksPostgresIT` modifica temporalmente valores TLS globales de la JVM y no debe ejecutarse en paralelo con otras pruebas que los utilicen. `--no-parallel` y `--max-workers=1` no sustituyen la revisi?n de paralelismo interno del ejecutor de pruebas.

Estos comandos son instrucciones de reproducci?n; no se ejecutaron al redactar esta evidencia.

## Pendientes

- Acordar con ADM, ENR, AUL y responsables de plataforma eventos, cargas, topic, serializaci?n, envelope, ACL, idempotencia y tratamiento de orden.
- Definir la fuente confiable de tenants del relay, operaci?n y permisos, observabilidad, recuperaci?n y pol?ticas de retenci?n antes de habilitar publicaci?n.
- Completar el escaneo definitivo de secretos y la revisi?n externa. No presentar el contrato candidato como aprobado ni como evidencia de integraci?n de consumidores.
