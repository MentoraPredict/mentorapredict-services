# Evidencias MPC-501: pruebas de Academic Service

## Alcance y resultados

MPC-501 cubre pruebas de cupo, cambios de periodo, autorizaci?n, aislamiento y contratos de ACA. Se a?adieron dos escenarios integrales de activaci?n para verificar la frontera segura y sus efectos hasta Kafka.

Resultados confirmados por el usuario:

| Control | Resultado |
| --- | --- |
| Pruebas unitarias | 53 aprobadas |
| Pruebas de integraci?n | 79 aprobadas |
| Total | 132 aprobadas; 0 fallidas; 0 omitidas |
| Build y controles de calidad | Aprobados |
| Cobertura del dominio | ?ltima medici?n de MPC-500: 96,05 % (146/152 l?neas) |

La cifra de cobertura corresponde a la ?ltima medici?n informada de MPC-500; no se afirma una medici?n nueva para MPC-501.

## Matriz de requisitos y pruebas

| Requisito Jira | Pruebas existentes | Cobertura relevante |
| --- | --- | --- |
| Cupo | `CupoConcurrenteIT`, `CicloVidaAcademicoIT`, `CicloVidaCarrerasIT` | Actualizaciones con la misma versi?n, estados incompatibles y carreras con cierre. |
| Cambios de periodo | `PeriodoConcurrenteIT`, `CicloVidaAcademicoIT`, `CicloVidaCarrerasIT` | Activaci?n y edici?n concurrentes, versiones obsoletas, cierre, anulaci?n y carreras con creaci?n de grupos. |
| Autorizaci?n | `SeguridadJwtAcademicaTest`, `JwtCriptograficoTest`, `JwtJwksPostgresIT`, `ActivacionE2EIT` | Identidad, firma, claims, autorizaci?n con pol?tica de prueba y denegaci?n. |
| Aislamiento | `AislamientoGrpcPostgresIT`, `IntegridadEstructuraIT`, `OutboxAcademicoIT`, `TenantScopeGrpcTest` | Recursos y cursores entre tenants, RLS y restauraci?n de contexto. |
| Contratos ACA | `AcademicContractTest`, `ContratoEventosKafkaIT`, `RpcAcademicosPostgresIT` | Mensajes y RPC candidatos; validaci?n del modelo Avro candidato frente a los cuatro eventos JSON adaptados. |
| Atomicidad y publicaci?n | `OutboxAcademicoIT`, `OutboxConcurrenciaIT`, `ReservasAcademicasIT`, `RelayRecuperacionKafkaIT`, `ActivacionE2EIT` | Registro transaccional, reservas, recuperaci?n, duplicados y flujo de activaci?n a Kafka. |

Las evidencias de fases anteriores se detallan en [MPC-498](evidencias-mpc-498.md), [MPC-499](evidencias-mpc-499.md) y [MPC-500](evidencias-mpc-500.md).

## Flujo integral de prueba

```mermaid
flowchart LR
    C[Cliente gRPC de prueba] -->|TLS y JWT firmado| G[Servidor gRPC ACA]
    G --> I[Interceptor y decodificador JWT]
    I -->|HTTPS| J[JWKS local de prueba]
    I -->|tenant y pol?tica de prueba| A[Caso de uso ACA]
    A --> T[Transacci?n PostgreSQL]
    T --> P[(Periodo)]
    T --> O[(Outbox)]
    O --> R[Relay ACA]
    R -->|env?o y ACK| K[Kafka de prueba]
    R -->|token vigente| O
```

`ActivacionE2EIT` usa JWT firmados, JWKS HTTPS local, TLS, PostgreSQL y Kafka reales con Testcontainers. La pol?tica y los datos son exclusivamente de prueba. El servidor de prueba se monta mediante las fixtures existentes; no se habilitan por defecto el listener gRPC ni el relay fuera de las pruebas.

| Escenario | Comprobaciones |
| --- | --- |
| `activacionAutorizadaLlegaAlBrokerConIdPersistido` | La respuesta informa periodo activo y versi?n 1; la fila Outbox corresponde al tenant y versi?n, pasa a publicada despu?s del env?o, y el mensaje recibido conserva tenant, versi?n, clave y `eventId` de la fila. |
| `activacionSinPermisoNoCambiaEstadoNiPublica` | El usuario autenticado sin el rol de prueba recibe `PERMISSION_DENIED`; el periodo sigue planificado con versi?n cero, no se crea fila Outbox para ?l y no se observa un mensaje de ese tenant durante la ventana de comprobaci?n. |

## Comandos reproducibles

Desde la ra?z del monorepo, con JDK que incluya `keytool`, Python accesible como `python` y Docker disponible para Testcontainers:

```powershell
.\gradlew.bat "-PpythonExecutable=python" :services:academic-service:integrationTest --tests "ec.edu.mentora.aca.infrastructure.grpc.ActivacionE2EIT" --tests "ec.edu.mentora.aca.infrastructure.grpc.JwtJwksPostgresIT" --no-parallel --max-workers=1
```

Para el build y los controles de integraci?n:

```powershell
.\gradlew.bat "-PpythonExecutable=python" :libs:contracts:build :services:academic-service:build :services:academic-service:integrationTest :services:academic-service:checkstyleIntegrationTest :services:academic-service:spotbugsIntegrationTest --no-parallel --max-workers=1
```

Las fixtures JWKS modifican temporalmente la configuraci?n TLS predeterminada de la JVM y la restauran al finalizar. No ejecutar estas pruebas en paralelo con otras que dependan de ella; limitar workers de Gradle no sustituye revisar el paralelismo interno del ejecutor de pruebas. Los comandos son instrucciones de reproducci?n y no se ejecutaron al redactar esta evidencia.

## Limitaciones y pendientes

- La autorizaci?n de `ActivacionE2EIT` usa una pol?tica expl?cita de prueba. No acredita una matriz de permisos de producci?n, pertenencia institucional ni acuerdos de identidad o delegaci?n.
- El escenario negativo observa Kafka durante dos segundos despu?s del intento; su resultado se limita a esa ventana. El estado y la ausencia de fila Outbox se verifican por separado.
- Los contratos Protobuf y Avro siguen siendo candidatos. El relay publica JSON provisional; la validaci?n del modelo Avro adapta el payload y no demuestra serializaci?n Avro de cable ni compatibilidad con consumidores actuales.
- Permanecen pendientes acuerdos con plataforma y consumidores sobre autorizaci?n, topics, serializaci?n, ACL, deduplicaci?n y operaci?n. No se garantiza orden estricto ni exactly-once; el listener gRPC y la publicaci?n del relay permanecen deshabilitados por defecto.
