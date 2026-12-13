# MPC-494: modelo de dominio y persistencia de People Service

## Objetivo y alcance

People Service (PEO) gestiona personas de la institución activa, sus perfiles de
estudiante, docente y representante, y los vínculos entre estudiantes y
representantes. Este documento describe el código y las migraciones locales, sus
invariantes y la evidencia de pruebas. No constituye una aprobación administrativa
de MPC-494: el entregable y sus evidencias deben vincularse a MPC-484.

## Modelo de dominio

- `Persona` conserva un identificador, un bloque `DatosPersonalesCifrados` y un
  `EstadoPersona`. `registrar` crea una persona activa; `actualizarDatos` conserva
  la identidad y el estado.
- `DatosPersonalesCifrados` es un objeto de valor con bytes no vacíos y copias
  defensivas. PEO no verifica que esos bytes sean ciphertext auténtico.
- `PerfilEstudiante` y `PerfilDocente` identifican una persona, un código
  institucional y un `EstadoPerfil`. `PerfilRepresentante` identifica una persona
  y un estado. Los perfiles se registran inicialmente como activos.
- `VinculoEstudianteRepresentante` identifica los extremos, el `TipoVinculo` y si
  es principal. Los extremos se guardan como UUID, no como referencias Java a
  objetos de perfil.
- `RolInstitucional` enumera los perfiles que aparecen en las consultas; esos
  valores no son concesiones de autorización del JWT.

El diagrama muestra campos y referencias por identificador del dominio. Las
cardinalidades y claves de persistencia se muestran en el diagrama relacional.

```mermaid
classDiagram
    class Persona {
        UUID id
        DatosPersonalesCifrados datos
        EstadoPersona estado
    }
    class DatosPersonalesCifrados {
        byte[] valor
    }
    class PerfilEstudiante {
        UUID personaId
        String codigoInstitucional
        EstadoPerfil estado
    }
    class PerfilDocente {
        UUID personaId
        String codigoInstitucional
        EstadoPerfil estado
    }
    class PerfilRepresentante {
        UUID personaId
        EstadoPerfil estado
    }
    class VinculoEstudianteRepresentante {
        UUID estudianteId
        UUID representanteId
        TipoVinculo tipo
        boolean principal
    }
    class EstadoPersona {
        <<enumeration>>
        ACTIVA
        INACTIVA
    }
    class EstadoPerfil {
        <<enumeration>>
        ACTIVO
        INACTIVO
    }
    class TipoVinculo {
        <<enumeration>>
        MADRE
        PADRE
        TUTOR_LEGAL
        OTRO
    }
    Persona --> DatosPersonalesCifrados : datos
    Persona --> EstadoPersona : estado
    PerfilEstudiante ..> Persona : personaId
    PerfilDocente ..> Persona : personaId
    PerfilRepresentante ..> Persona : personaId
    PerfilEstudiante --> EstadoPerfil : estado
    PerfilDocente --> EstadoPerfil : estado
    PerfilRepresentante --> EstadoPerfil : estado
    VinculoEstudianteRepresentante ..> PerfilEstudiante : estudianteId
    VinculoEstudianteRepresentante ..> PerfilRepresentante : representanteId
    VinculoEstudianteRepresentante --> TipoVinculo : tipo
```

## Modelo PostgreSQL

Las relaciones se apoyan en claves compuestas que incluyen `tenant_id`. Un perfil
pertenece a una persona del mismo tenant; una persona puede tener cero o un perfil
de cada tipo. Un estudiante y un representante pueden participar en cero o varios
vínculos. El índice parcial limita a uno los vínculos principales de cada
estudiante en una institución; no exige que exista uno. Outbox tiene `tenant_id`,
pero las migraciones no definen una FK desde él a persona ni a una tabla tenant.

```mermaid
erDiagram
    PERSONA {
        uuid tenant_id PK
        uuid id PK
        bytea datos_cifrados
        varchar estado
    }
    PERFIL_ESTUDIANTE {
        uuid tenant_id PK, FK
        uuid persona_id PK, FK
        varchar codigo_institucional
        varchar estado
    }
    PERFIL_DOCENTE {
        uuid tenant_id PK, FK
        uuid persona_id PK, FK
        varchar codigo_institucional
        varchar estado
    }
    PERFIL_REPRESENTANTE {
        uuid tenant_id PK, FK
        uuid persona_id PK, FK
        varchar estado
    }
    VINCULO_ESTUDIANTE_REPRESENTANTE {
        uuid tenant_id PK, FK
        uuid estudiante_id PK, FK
        uuid representante_id PK, FK
        varchar tipo
        boolean principal
    }
    OUTBOX_EVENTO {
        uuid id PK
        uuid tenant_id
        varchar topic
        jsonb payload
        timestamptz occurred_at
        timestamptz published_at
        integer attempts
        uuid reserva_id
        timestamptz reserva_hasta
        timestamptz reintentar_desde
    }
    PERSONA ||--o| PERFIL_ESTUDIANTE : tiene
    PERSONA ||--o| PERFIL_DOCENTE : tiene
    PERSONA ||--o| PERFIL_REPRESENTANTE : tiene
    PERFIL_ESTUDIANTE ||--o{ VINCULO_ESTUDIANTE_REPRESENTANTE : estudiante
    PERFIL_REPRESENTANTE ||--o{ VINCULO_ESTUDIANTE_REPRESENTANTE : representante
```

En las FK de vínculos, `tenant_id` se comparte con ambos extremos. Las relaciones
del diagrama no implican que los objetos de dominio mantengan colecciones o
referencias directas entre sí.

## Invariantes y restricciones

| Regla | Lugar de aplicación |
| --- | --- |
| Persona requiere ID, datos y estado; el bloque debe contener bytes. | Dominio; `NOT NULL` y longitud positiva en V1. |
| Estudiante y docente requieren código no blanco; el dominio elimina espacios en los extremos. | Dominio; `varchar(80)` y `CHECK` en V1; límites de entrada en OpenAPI. |
| El código es único por tenant dentro de cada tabla de perfil. Puede repetirse entre instituciones y entre las tablas de estudiante y docente. | `UNIQUE (tenant_id, codigo_institucional)` en V1. |
| Cada perfil apunta a una persona del mismo tenant y solo puede haber uno de cada tipo por persona y tenant. | PK y FK compuestas en V1; los casos de uso consultan la persona antes de registrar. |
| Un vínculo requiere extremos y tipo, y no puede unir una persona consigo misma. | Dominio y `CHECK` en V1. |
| El estudiante y el representante del vínculo deben tener los perfiles correspondientes en el mismo tenant. | Casos de uso y FK compuestas en V1. |
| Un estudiante puede tener varios representantes no principales y como máximo uno principal por tenant. | Índice único parcial en V1. |
| Los estados persistidos se restringen a los valores de persona y perfil; el tipo de vínculo se expresa mediante una enumeración en el dominio. | Enumeraciones de dominio y `CHECK` de estado de V1; V1 no define un `CHECK` para los valores de `tipo`. |

## Migraciones Flyway

| Migración | Responsabilidad |
| --- | --- |
| `V1__crear_esquema_personas.sql` | Crea personas, perfiles y vínculos, sus claves, restricciones, índices, políticas RLS forzadas y permisos del rol de aplicación. |
| `V2__crear_outbox_eventos.sql` | Crea `outbox_evento`, su clave, control de intentos e índice de pendientes. |
| `V3__aislar_outbox_por_tenant.sql` | Activa y fuerza RLS en Outbox, restringe acceso directo y define funciones de lectura, confirmación y fallo para el relay. |
| `V4__reservar_eventos_outbox.sql` | Añade reservas y fecha de reintento, y funciones para reservar con `SKIP LOCKED`, confirmar o registrar fallo con token de reserva. |

## Pertenencia institucional y aislamiento

La frontera HTTP valida el JWT y obtiene la institución del claim `tid`; el filtro
establece y limpia `TenantContext`. Los casos de uso de perfiles consultan la
persona en ese contexto. La asociación de un vínculo comprueba los perfiles
estudiante y representante mediante consultas del tenant activo.

`TenantJdbc` exige contexto, añade el tenant a las consultas y establece
`app.tenant_id` de forma local a la transacción. Las PK y FK compuestas y RLS
forzado refuerzan el aislamiento en PostgreSQL. Esto depende de usar el contexto,
la transacción y los roles de base de datos previstos. Las funciones privilegiadas
del relay de Outbox tienen un alcance distinto de las consultas institucionales.

## Trazabilidad requisito–implementación–prueba

| Requisito | Implementación | Prueba o evidencia |
| --- | --- | --- |
| Modelo de persona y datos | `domain/Persona.java`, `domain/DatosPersonalesCifrados.java`; V1. | `ModeloPersonasTest`, `DatosPersonalesDomainTest`. |
| Perfiles e identidad de persona | `domain/PerfilEstudiante.java`, `PerfilDocente.java`, `PerfilRepresentante.java`; casos de uso y V1. | `PerfilesDomainTest`, `RegistroCasosExitososTest`, `RegistroPersonaInexistenteTest`. |
| Unicidad institucional de códigos | `PerfilesJdbcAdapter.java`; PK y `UNIQUE` de V1. | `RestriccionesPerfilesIT`, incluidas inserciones concurrentes. |
| Invariantes y principalidad de vínculos | `VinculoEstudianteRepresentante.java`, `AsociarRepresentanteService.java`, `VinculosJdbcAdapter.java`; V1. | `VinculoDomainTest`, `RestriccionesVinculosIT`, `VinculoAislamientoRlsIT`. |
| Pertenencia y RLS | `TenantJwtContext.java`, `TenantContextFilter.java`, `TenantJdbc.java`; PK/FK y políticas de V1. | `TenantContextFilterTest`, `PersonasApiIT`, `AislamientoPerfilesVinculosApiIT`, `SqlAislamientoRlsIT`. |
| Outbox propio y transacciones | `OutboxEventoPeoAdapter.java`; V2–V4. | `AtomicidadComandosPeoIT`, `ReservaOutboxIT`, `RelayKafkaPeoTest`; evidencia de MPC-496. |
| Límites hexagonales | Puertos en `application/port` y adaptadores en `infrastructure`. | `ArquitecturaHexagonalTest` y puerta de arquitectura reportados como aprobados. |

## Resultados y referencias

La persona ejecutora reporta **58 pruebas unitarias y 35 de integración
aprobadas**, sin fallos ni omisiones, y **100 % de líneas del dominio (61/61)**,
frente al mínimo del 80 %. Son resultados locales reportados, no una nueva
ejecución realizada para este documento. El detalle de comandos e informes está en
[evidencias-mpc-497.md](evidencias-mpc-497.md).

- **MPC-495:** JWT, roles, contexto tenant y pruebas de aislamiento, referidos en
  [evidencias-mpc-497.md](evidencias-mpc-497.md).
- **MPC-496:** Outbox y eventos; diferencias con consumidores en
  [compatibilidad-eventos-mpc-496.md](compatibilidad-eventos-mpc-496.md).
- **MPC-497:** pruebas de restricciones, privacidad, aislamiento, contratos y
  controles locales en [evidencias-mpc-497.md](evidencias-mpc-497.md).

## Limitaciones y dependencias

- Los casos HTTP de integración usan autenticación simulada; no prueban el camino
  desplegado Gateway–Identity–Valkey–PEO ni la protección frente al acceso directo.
- La validación criptográfica del bloque personal, el productor autorizado y el
  ciclo de claves requieren acuerdos externos; la codificación de bytes no los prueba.
- La integración de permisos finos, revocación y contratos de eventos con otros
  módulos sigue pendiente. El Outbox propio ofrece entrega al menos una vez, por
  lo que los consumidores deben tratar duplicados.
- La revisión externa, el escaneo definitivo de los archivos preparados y la
  vinculación de evidencias a MPC-484 deben confirmarse para el cierre administrativo.
