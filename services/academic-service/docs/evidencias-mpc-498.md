# MPC-498 — Evidencias del modelo académico

## 1. Objetivo y alcance

MPC-498 tiene como alcance oficial modelar **periodos, niveles, cursos, paralelos y cupos**, e implementar migraciones, restricciones y claves por institución. Academic Service (ACA) es dueño de la estructura académica y la capacidad; matrícula, reservas y admisiones no forman parte de esta implementación.

Este documento recoge el estado inspeccionado de los fuentes y los resultados finales **confirmados por el usuario**. No representa una ejecución independiente de las pruebas ni una aceptación funcional o de despliegue. Las pruebas utilizan datos sintéticos.

## 2. Arquitectura hexagonal

- `domain`: registros inmutables de periodo, nivel, curso y paralelo, objetos de valor, estados y validaciones. No depende de Spring ni JDBC.
- `application`: servicios y puertos de entrada para crear, consultar y actualizar la estructura, activar periodos y actualizar capacidad; puertos de salida para repositorios. Algunos servicios delimitan transacciones de Spring.
- `infrastructure`: adaptadores JDBC, mappers, consultas por tenant y PostgreSQL/Flyway. La composición de beans se encuentra en la raíz del servicio.
- `interfaces`: no existe un adaptador de negocio REST o gRPC implementado. El [proto de ACA](../../../libs/contracts/proto/academic-service/v1/README.md) es candidato y requiere revisión; no es evidencia de un servidor o cliente implementado.
- `ArquitecturaHexagonalTest` aplica las reglas compartidas de ArchUnit.

## 3. Modelo e invariantes

| Elemento | Estado y responsabilidad implementada |
| --- | --- |
| `PeriodoAcademico` | Identificador, código, nombre, fechas, estado y versión `long`. Inicio no posterior al fin. Se crea planificado; solo uno planificado puede editarse o activarse. Estados: `PLANIFICADO`, `ACTIVO`, `CERRADO`, `ANULADO`; no se implementan operaciones de cierre, anulación o reapertura. |
| `NivelEducativo` | Código y nombre obligatorios, orden positivo, estado activo/inactivo. Un nivel no puede pasar de activo a inactivo si tiene cursos activos de su institución. |
| `GradoCurso` | Pertenece a un nivel por ID; orden positivo y estado activo/inactivo. Crear o actualizar como activo exige nivel activo. No puede pasar de activo a inactivo si tiene paralelos operativos en periodos vigentes. |
| `ParaleloGrupo` | Referencia periodo y curso por ID, contiene código, cupo, estado y versión. Se crea planificado; estados representados: `PLANIFICADO`, `ABIERTO`, `CERRADO`. |
| `CupoAcademico` | Capacidad positiva y ocupación entre cero y capacidad; disponibles es la diferencia. La capacidad no puede reducirse por debajo de la ocupación. |
| `CodigoInstitucional` | Valor normalizado con `strip` y mayúsculas `Locale.ROOT`; no vacío y máximo 64 puntos de código tras normalizar. |

Para la desactivación de curso, un periodo es vigente si está `PLANIFICADO` o `ACTIVO`; un paralelo es operativo si está `PLANIFICADO` o `ABIERTO` en un periodo vigente. Los registros y relaciones existentes no se eliminan. Estas nuevas reglas requieren **revisión funcional** antes de considerarlas aceptadas por el negocio.

## 4. Diagrama de clases

El diagrama representa referencias por identificador, no objetos embebidos ni colecciones navegables que no existan en el código.

```mermaid
classDiagram
    class PeriodoAcademico {
        UUID id
        CodigoInstitucional codigo
        String nombre
        LocalDate fechaInicio
        LocalDate fechaFin
        EstadoPeriodoAcademico estado
        long version
        +actualizar(datos) PeriodoAcademico
        +activar() PeriodoAcademico
    }
    class NivelEducativo {
        UUID id
        CodigoInstitucional codigo
        String nombre
        int orden
        EstadoNivelEducativo estado
        +puedeRecibirCursos() boolean
    }
    class GradoCurso {
        UUID id
        UUID nivelEducativoId
        CodigoInstitucional codigo
        String nombre
        int orden
        EstadoCurso estado
        +puedeRecibirGrupos() boolean
    }
    class ParaleloGrupo {
        UUID id
        UUID periodoAcademicoId
        UUID gradoCursoId
        CodigoInstitucional codigo
        CupoAcademico cupo
        EstadoGrupo estado
        long version
        +actualizarCupo(capacidad) ParaleloGrupo
    }
    class CupoAcademico {
        int capacidad
        int ocupados
        +disponibles() int
        +ocupar() CupoAcademico
        +liberar() CupoAcademico
        +cambiarCapacidad(capacidad) CupoAcademico
    }
    class CodigoInstitucional {
        String valor
    }
    PeriodoAcademico --> CodigoInstitucional
    NivelEducativo --> CodigoInstitucional
    GradoCurso --> CodigoInstitucional
    ParaleloGrupo --> CodigoInstitucional
    ParaleloGrupo *-- CupoAcademico
    GradoCurso ..> NivelEducativo : nivelEducativoId
    ParaleloGrupo ..> GradoCurso : gradoCursoId
    ParaleloGrupo ..> PeriodoAcademico : periodoAcademicoId
```

## 5. Esquema entidad–relación

Las relaciones mostradas se implementan mediante FK compuestas que incluyen `tenant_id`; las versiones se incorporan en V2 y V4. El diagrama no representa `CupoAcademico` como tabla independiente.

```mermaid
erDiagram
    PERIODO_ACADEMICO ||--o{ PARALELO_GRUPO : "tenant_id, periodo_id"
    NIVEL_EDUCATIVO ||--o{ GRADO_CURSO : "tenant_id, nivel_id"
    GRADO_CURSO ||--o{ PARALELO_GRUPO : "tenant_id, curso_id"
    PERIODO_ACADEMICO {
        uuid tenant_id PK
        uuid id PK
        varchar codigo
        varchar nombre
        date fecha_inicio
        date fecha_fin
        varchar estado
        bigint version
    }
    NIVEL_EDUCATIVO {
        uuid tenant_id PK
        uuid id PK
        varchar codigo
        varchar nombre
        integer orden
        varchar estado
    }
    GRADO_CURSO {
        uuid tenant_id PK
        uuid id PK
        uuid nivel_id FK
        varchar codigo
        varchar nombre
        integer orden
        varchar estado
    }
    PARALELO_GRUPO {
        uuid tenant_id PK
        uuid id PK
        uuid periodo_id FK
        uuid curso_id FK
        varchar codigo
        integer capacidad
        integer ocupados
        varchar estado
        bigint version
    }
```

Las cuatro tablas tienen PK `(tenant_id, id)`. La unicidad cubre código de periodo por tenant; código y orden de nivel por tenant; código y orden de curso por tenant y nivel; y código de paralelo por tenant, periodo y curso. Hay `CHECK` de códigos, nombres, estados, fechas, orden, cupos y versiones. Los índices explícitos cubren estado/fechas del periodo, nivel/orden del curso y periodo/estado o curso del paralelo; las PK y restricciones únicas tienen sus propios índices.

## 6. Evolución de migraciones

| Versión | Contenido |
| --- | --- |
| V1 | Cuatro tablas, claves compuestas, restricciones, índices, RLS habilitada y forzada. La V1 histórica concede permisos a `svc_app`; la alternativa para base nueva los concede a `aca_app`. |
| V2 | `version bigint` no negativa en `paralelo_grupo` e índice único parcial: máximo un periodo `ACTIVO` por tenant. |
| V3 común | Concede explícitamente `SELECT`, `INSERT` y `UPDATE` a `aca_app` sobre las cuatro tablas. No añade ni revoca `DELETE`, ni cambia los permisos heredados de `svc_app`. |
| V4 común | Añade `version bigint NOT NULL DEFAULT 0` a `periodo_academico`, con `CHECK` no negativo; los registros existentes reciben cero. |

Fuentes: [V1 histórica](../src/main/resources/db/migration/V1__crear_estructura_academica.sql), [V2 histórica](../src/main/resources/db/migration/V2__controlar_periodos_activos_y_cupos.sql), [V3](../src/main/resources/db/aca-common/V3__conceder_permisos_academicos.sql) y [V4](../src/main/resources/db/aca-common/V4__versionar_periodos.sql).

## 7. Compatibilidad Flyway

| Historia de la base | Ubicaciones seleccionadas explícitamente |
| --- | --- |
| Nueva y vacía, con roles independientes | `classpath:db/aca-fresh,classpath:db/aca-common` |
| V1 histórica compatible | `classpath:db/migration,classpath:db/aca-common` |
| V1 `aca-fresh` compatible | `classpath:db/aca-fresh,classpath:db/aca-common` |

Las dos V1 tienen distinto checksum. No seleccionar ambas raíces a la vez ni cambiar de raíz sobre un historial existente. Antes de migrar, el responsable debe identificar base, historia, checksums, propiedad y permisos. No se usa `repair`, `clean` ni `baseline` para forzar compatibilidad.

**La configuración efectiva de Flyway en los entornos desplegados permanece pendiente de verificación.** La configuración por defecto sigue apuntando a la ruta histórica si no se sobrescribe; la ubicación común debe seleccionarse explícitamente. La transferencia de propiedad histórica de tablas e historial requiere coordinación con plataforma o DBA; el escenario de pruebas que la simula no autoriza cambios en infraestructura compartida.

## 8. Roles y mínimo privilegio

`aca_migrator` necesita conexión y autoridad sobre esquema, objetos ACA e historial Flyway para aplicar las migraciones. `aca_app` necesita conexión, uso del esquema y permisos de lectura, inserción y actualización sobre las cuatro tablas. No debe ser propietario de ellas, tener DDL, `SUPERUSER`, `BYPASSRLS` ni acceso al historial Flyway.

Los roles se aprovisionan fuera de las migraciones. V3 no resuelve automáticamente la titularidad histórica ni elimina concesiones a `svc_app`. La V1 `aca-fresh` ya concede `DELETE`; su uso o revocación y los permisos heredados deben revisarse por separado. El mínimo privilegio debe verificarse con permisos **efectivos** y membresías del entorno real.

## 9. Aislamiento institucional

Las cuatro tablas usan `ENABLE ROW LEVEL SECURITY` y `FORCE ROW LEVEL SECURITY`; las políticas aplican `USING` y `WITH CHECK` sobre `app.tenant_id`. Los adaptadores exigen `TenantContext`, establecen el tenant local a la transacción y filtran consultas por `tenant_id`. Las FK compuestas impiden enlazar registros pertenecientes a otra institución.

RLS no autentica por sí sola al titular de una credencial ni decide qué institución puede utilizar. El futuro adaptador debe establecer un contexto autorizado y confiable. Las pruebas negativas de RLS y FK no sustituyen esa frontera de autenticación.

## 10. Carreras y correcciones

Las pruebas de caracterización identificaron lecturas de estado que podían quedar obsoletas al crear o actualizar cursos frente a desactivar niveles, y al crear paralelos frente a desactivar cursos o niveles. También se identificó una activación que podía sobrescribir una edición de periodo confirmada. La corrección usa bloqueos para las validaciones entre entidades y una escritura de activación que modifica solo estado y versión. La versión esperada rechaza cambios obsoletos.

Las pruebas de concurrencia utilizan PostgreSQL mediante Testcontainers, sincronización acotada y servicios de Spring. El usuario confirmó el resultado global indicado en la sección 16; esta evidencia no identifica una ejecución individual adicional para cada método.

## 11. Concurrencia y transacciones

- Las operaciones de creación y actualización de curso y creación de paralelo son transaccionales. Las lecturas de validación usan `FOR SHARE` y requieren una transacción activa; los bloqueos se mantienen hasta su finalización.
- Desactivar un nivel adquiere `FOR UPDATE` sobre ese nivel antes de comprobar cursos activos. Actualizar un curso bloquea primero el nivel y después adquiere `FOR UPDATE` sobre el curso antes de comprobar paralelos operativos.
- El orden de los recursos bloqueados en la creación de paralelo es **periodo → nivel → curso**. Se lee inicialmente el curso para conocer su nivel; después se bloquea el nivel y se vuelve a leer el curso bajo bloqueo para detectar un cambio de referencia.
- Las escrituras de periodo usan versión esperada y estado permitido; la activación solo modifica estado y versión. La capacidad usa actualización condicionada por versión y ocupación. Ambos modelos usan `long` y PostgreSQL `bigint` para versión.
- El índice único parcial y los `CHECK` de PostgreSQL son barreras finales; no sustituyen las validaciones y transacciones de aplicación.

Los futuros cambios de estado de periodos o paralelos deben respetar y revisar este protocolo, en particular el orden de adquisición. La consulta de paralelos para desactivar curso no bloquea periodos en orden inverso; actualmente no existe operación de cierre o reapertura y los estados planificado y activo son ambos vigentes. Las transacciones bloqueantes deben mantenerse cortas y sin llamadas externas.

## 12. Invariantes de desactivación

La comprobación y la actualización se ejecutan en una transacción. Una creación concurrente de curso o paralelo debe coordinarse con el bloqueo del padre correspondiente. Los niveles con solo cursos inactivos pueden desactivarse; los paralelos cerrados o asociados a periodos cerrados/anulados no bloquean por sí solos la desactivación de curso. Las pruebas cubren combinaciones de estados, relaciones conservadas y tenants separados.

Estas reglas se implementaron con la definición aprobada en la conversación; su **revisión funcional sigue pendiente**. Los posibles datos históricos incompatibles no han sido inspeccionados ni corregidos automáticamente.

## 13. Versiones y longitudes

Periodo y paralelo usan versión `long` en dominio y puertos correspondientes, y `bigint` en PostgreSQL. La actualización de cupo acepta una versión superior a `Integer.MAX_VALUE` sin conversión a `int`. La versión esperada de periodo debe incorporarse al contrato gRPC de MPC-499.

Los códigos se limitan a 64 puntos de código después de normalizar y los nombres a 160, de acuerdo con las longitudes `varchar`. Java usa `strip` y `Locale.ROOT`; PostgreSQL usa `btrim` y `upper` dependiente de colación. La normalización Unicode **no es completamente equivalente**; PostgreSQL tampoco admite NUL. No se ha acordado una política común de caracteres.

## 14. Matriz requisito–implementación–prueba–resultado

Los resultados de la última columna se basan en la confirmación global del usuario: 37 unitarias y 40 de integración aprobadas. Los nombres identifican pruebas existentes, no ejecuciones individuales registradas en este documento.

| Requisito | Implementación | Pruebas representativas | Resultado comunicado |
| --- | --- | --- | --- |
| Periodos, estados y fechas | `PeriodoAcademico`, V1/V4, servicios y JDBC | `PeriodoAcademicoTest`, `PersistenciaPeriodoIT`, `PeriodoConcurrenteIT` | Suite aprobada |
| Niveles y cursos | Dominio, puertos y adaptadores JDBC | `NivelEducativoTest`, `GradoCursoTest`, `PersistenciaCatalogoIT` | Suite aprobada |
| Paralelos y cupos | `ParaleloGrupo`, `CupoAcademico`, restricciones y actualización condicionada | `ParaleloGrupoTest`, `CupoAcademicoTest`, `PersistenciaGrupoIT`, `CupoConcurrenteIT` | Suite aprobada |
| Desactivaciones | Bloqueos y comprobaciones en servicios y repositorios | `DesactivarNivelServiceTest`, `DesactivarCursoServiceTest`, `DesactivacionAcademicaIT` | Suite aprobada; revisión funcional pendiente |
| Concurrencia entre entidades | Lecturas con bloqueo y transacciones | `CarrerasEstadoIT`, `LimitesRealesIT` | Suite aprobada |
| Migraciones y roles | V1–V4, dos raíces y ubicación común | `MigracionesIT`, `MigracionHistoricaIT` | Suite aprobada; configuración desplegada pendiente |
| RLS y relaciones entre instituciones | RLS forzada, filtros y PK/FK compuestas | `AislamientoRlsIT`, `RelacionesTenantIT`, `IntegridadEstructuraIT` | Suite aprobada; autenticación de frontera pendiente |
| Arquitectura | Puertos y adaptadores, reglas compartidas | `ArquitecturaHexagonalTest` | Aprobada según usuario |
| Longitudes | Validaciones de dominio y `varchar` | `CodigoInstitucionalTest`, `LongitudAcademicaTest` | Suite aprobada; equivalencia Unicode parcial |

## 15. Comandos reproducibles

Desde la raíz del repositorio, con JDK y Docker disponibles para Testcontainers:

```powershell
.\gradlew.bat :services:academic-service:test
.\gradlew.bat :services:academic-service:integrationTest
.\gradlew.bat :services:academic-service:build
.\gradlew.bat :services:academic-service:jacocoTestReport
```

El `build` no sustituye la ejecución explícita de `integrationTest`. Para una instalación nueva aislada, configurar además las ubicaciones Flyway aprobadas y aprovisionar previamente los roles; no usar esa selección para cambiar un historial existente sin verificación.

## 16. Resultados finales comunicados

| Indicador | Resultado confirmado por el usuario |
| --- | ---: |
| Pruebas unitarias aprobadas | 37 |
| Pruebas de integración aprobadas | 40 |
| Total aprobado | 77 |
| Fallidas | 0 |
| Líneas de dominio cubiertas | 129 de 134 |
| Líneas de dominio no cubiertas | 5 |
| Cobertura de líneas de dominio | 96,27 % |
| Mínimo exigido | 80 % |
| Build, Spotless, Checkstyle y SpotBugs | Aprobados |
| Arquitectura hexagonal y Quality Gates | Aprobados |

Estos valores fueron proporcionados por el usuario. No se reproduce aquí un informe independiente, una fecha de ejecución ni un identificador de revisión no aportados.

## 17. Decisiones de arquitectura

1. **Modelo separado de persistencia:** las entidades y objetos de valor no dependen de JDBC; los puertos permiten verificar las reglas sin acoplar el dominio a PostgreSQL.
2. **Claves compuestas y RLS:** las relaciones y el acceso se limitan por institución, con defensa adicional en base de datos.
3. **Dos raíces V1 temporales y migraciones comunes:** preservan los checksums históricos y permiten evolucionar ambas instalaciones sin reescribir V1–V3.
4. **Concurrencia híbrida:** bloqueos de filas para validaciones entre entidades, versión optimista para periodo y cupo, y restricciones de base como última barrera.
5. **Límites de servicio:** ACA conserva estructura y capacidad; ENR y ADM mantienen sus responsabilidades. No se infiere un protocolo de reservas a partir de los métodos del valor de cupo.

## 18. Riesgos residuales y dependencias

- La configuración Flyway y los roles efectivos de los entornos desplegados deben verificarse con plataforma; la transferencia de propiedad histórica requiere coordinación con plataforma o DBA.
- Los posibles datos históricos incompatibles con las nuevas reglas no han sido inspeccionados. Se necesita una revisión de datos y un plan acordado antes de intervenir una base existente.
- Las nuevas reglas de negocio requieren revisión funcional. La equivalencia Unicode entre Java y PostgreSQL es incompleta.
- Los futuros cambios de estado deben respetar el protocolo de bloqueo; persisten riesgos de contención y deadlock si otras rutas adquieren recursos en otro orden.
- La autenticación y propagación confiable de tenant, los contratos de eventos y la interacción ACA–ENR no están resueltos por RLS ni por estas pruebas.
- El **escaneo definitivo de secretos**, la **revisión externa** y la **vinculación de estas evidencias en Jira** siguen pendientes. Este documento no afirma que hayan ocurrido.

## 19. Actividades posteriores

- **MPC-499:** gestión y adaptador de negocio; acordar el contrato gRPC, incorporar versión esperada de periodo y respuestas de conflicto/estado/ausencia, autenticar y autorizar el contexto institucional, y documentar los nuevos rechazos de desactivación.
- **MPC-500:** reconciliar esquemas y consumidores de eventos ACA y acordar publicación transaccional, idempotencia y el protocolo de capacidad/reserva con ENR y necesidades de ADM y AUL. No implementar responsabilidades de esos servicios en ACA.
- **MPC-501:** consolidar pruebas de aceptación de reglas, aislamiento, contratos y autorización sobre la configuración acordada; completar revisión externa y evidencia verificable en la tarea padre.
