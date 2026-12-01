# MPC-570: validación de compatibilidad del Módulo B

Estado: **PENDING APPROVAL**. Evidencia de código consultada en las ramas locales PEO y ACA y en `origin/feat/MPC-87-idn-account-creation`; no se fusionaron. Un contrato sintácticamente válido no demuestra compatibilidad operativa. Catálogo y fuentes: [MPC-569](../avro/module-b-events.md), [OpenAPI](../openapi/people-service.yaml), [notas PEO](../openapi/people-service-notes.md), [ACA](../proto/academic-service/v1/README.md).

## Matriz de compatibilidad

| Contrato / versión | Productor → consumidor | Sintaxis | Estructura / semántica / transporte | Aprobación y problema | Acción, responsable y Jira |
| --- | --- | --- | --- | --- | --- |
| OpenAPI PEO v1 | PEO → clientes | COMPATIBLE: validador OpenAPI | PARTIALLY COMPATIBLE: nueve métodos presentes en controladores de rama PEO; ejecución extremo a extremo NOT VERIFIED | PENDING APPROVAL: roles y seguridad requieren acuerdo | PEO y seguridad: integrar y verificar autorización, errores, aislamiento; MPC-567/570 |
| gRPC ACA v1 | PEO, ADM, ENR, SCH → ACA | COMPATIBLE: protoc 31.1 y Java | PARTIALLY COMPATIBLE: puertos ACA disponibles; servidor y clientes NOT IMPLEMENTED, transporte NOT VERIFIED | PENDING APPROVAL: propagación de identidad/tenant, errores y concurrencia | ACA y consumidores: acordar mapeos y seguridad; MPC-568/570 |
| PEO Avro v1 | PEO → IDN | COMPATIBLE: IDL compilado | INCOMPATIBLE: registro, campos, envelope, clave y semántica; ambos códigos observados usan JSON, no Avro binario | PENDING APPROVAL: conflicto en mismo archivo y tópico | PEO e IDN: acordar hecho, revisión y migración; MPC-569/570 |
| ACA Avro v1 candidato | ACA → ENR, AUL, ATT, GRD, CNV (borrador) | COMPATIBLE: IDL compilado | PARTIALLY COMPATIBLE: prueba local del payload; publicación, suscripciones, transporte y semántica NOT VERIFIED | PENDING APPROVAL: tópicos y campos no conciliados | ACA y consumidores: revisar contrato y tópico; MPC-569/570 |
| PEO / ACA → Módulo C | AUL, ATT, GRD, RPT | NOT VERIFIED extremo a extremo | NOT IMPLEMENTED consumidores observados; README no define payload completo | PENDING APPROVAL | Responsables B y C: acordar necesidades, topic, versión y privacidad; MPC-570 |

## Correspondencia OpenAPI

Las coincidencias siguientes son estáticas con la rama local `feat/MPC-484-peo-people-service`: implementan interfaces generadas, no prueban seguridad, manejo de errores o ejecución con el contrato de esta rama.

| Operación | Puerto / implementación | Estado y pendiente |
| --- | --- | --- |
| listarPersonas | PersonasUseCase / PersonasController | PARTIALLY COMPATIBLE; filtros y paginación bajo integración |
| crearPersona | PersonasUseCase / PersonasController | PARTIALLY COMPATIBLE; validar datos cifrados y permisos |
| obtenerPersona | PersonasUseCase / PersonasController | PARTIALLY COMPATIBLE; probar aislamiento |
| actualizarDatosPersonales | PersonasUseCase / PersonasController | PARTIALLY COMPATIBLE; validar permisos y errores |
| registrarPerfilEstudiante | PerfilesUseCase / PerfilesController | PARTIALLY COMPATIBLE; probar reglas |
| registrarPerfilDocente | PerfilesUseCase / PerfilesController | PARTIALLY COMPATIBLE; probar reglas |
| registrarPerfilRepresentante | PerfilesUseCase / PerfilesController | PARTIALLY COMPATIBLE; probar reglas |
| consultarRepresentantes | VinculosUseCase / VinculosController | PARTIALLY COMPATIBLE; privacidad e institución |
| asociarRepresentante | VinculosUseCase / VinculosController | PARTIALLY COMPATIBLE; probar relaciones entre tenants |

El validador comprueba sintaxis y referencias; la unicidad de los nueve operationId se comprueba explícitamente. JWT y roles descritos en contrato no prueban autorización efectiva. Verificar códigos de error, campos obligatorios, paginación y tratamiento de los bloques cifrados contra el servicio integrado; el contrato no demuestra que un valor base64 esté cifrado.

## ACA y consumidores

El proto versionado describe 17 RPC y usa mensajes, identificadores UUID y fechas representados en campos que requieren validación de dominio. Existen puertos de aplicación correspondientes en ACA; no se encontró adaptador gRPC en esa rama. Las listas no definen paginación y la versión de cupo usa `long` en el contrato mientras el comando de actualización observado usa `int`: revisar rango, traducción y bloqueo optimista. PEO, ADM, ENR y SCH son consumidores previstos, no clientes funcionales verificados. La identidad de servicio, tenant confiable, errores y metadatos requieren un acuerdo; no se propone una fachada REST adicional.

Los README de classroom referencian `mp.b.persona.v1`, `mp.b.matricula.v1`, `mp.a.periodo.v1`; attendance referencia `mp.b.persona.v1`. Grading y reporting referencian principalmente tópicos C. No se identificó un consumidor Kafka funcional en esos esqueletos ni payloads completos aceptados para la integración. El borrador académico menciona `anioId` y tipo para periodo, y grado/año/tutor para paralelo, que no coinciden directamente con los candidatos de ACA. `mp.a.periodo.v1` y `mp.aca.estructura.v1` no son evidencia de un tópico común aprobado. C y ACA deben acordar identificadores institucionales, campos, evento, versión y transporte.

## PEO e IDN: incompatibilidad y alternativas

PEO publica `EVT-PEO-PersonaRegistrada`, datos `personaId` y `estado`, en JSON a `mp.b.persona.v1`, con clave `tenantId`. IDN espera `EVT-PEO-PersonaRegistroActualizado`, `personId`, `revision` positiva y `registered`, y clave `tenant:person`. Además filtra `specversion=1.0`, `source=urn:mentora:people-service` y `tenantid`; el envelope PEO utiliza `tipo`, `tenantId` y otros nombres. La revisión en IDN protege la proyección de duplicados y eventos fuera de orden mediante actualización solo si es mayor. No hay evidencia de revisión persistida por persona en el evento PEO. `estado` y `registered` no son equivalentes demostrados. Los dos adaptadores observados transportan cadenas JSON: la incompatibilidad es de estructura y protocolo, no una diferencia demostrada de bytes Avro frente a JSON. Los IDL describen payloads; no prueban Avro en Kafka.

| Alternativa | Ventajas | Riesgos e impacto |
| --- | --- | --- |
| A: PEO adopta lo esperado por IDN | Satisface la proyección existente | Cambia productor y requiere persistir revisión monotónica; puede afectar consumidores y confundir hechos distintos |
| B: contrato común coordinado A/B | Define semántica, evolución y seguridad con ambos responsables | Requiere acuerdo, migración y pruebas de consumidores; no basta renombrar campos |
| C: eventos separados | Conserva hechos de negocio distintos y minimiza acoplamiento | Exige otro contrato y estrategia de versión/tópico, mayor coordinación y posible publicación adicional |

Recomendación: B para establecer el significado y las garantías; si creación y estado de registro son hechos distintos, aplicar C dentro de ese acuerdo. Definir origen y persistencia transaccional de revisión por persona y tenant, snapshot inicial, clave, envelope, serialización y migración, además de deduplicación y orden. A solo con evidencia de equivalencia y aceptación de afectados. No publicar nombres, documentos, credenciales, salud ni datos de menores innecesarios; los identificadores y vínculos también requieren protección.

## Seguridad, entrega y decisiones

OpenAPI describe JWT y roles, pero la autorización real debe comprobarse en el servicio. El contexto institucional debe proceder de identidad autenticada y propagarse confiablemente; en gRPC todavía no hay mecanismo de identidad de servicio aceptado. Avro solo describe payload: tenant, identidad, correlation ID y causation ID requieren acuerdo de envelope; no asumir nombres ni que la identidad del usuario equivale a la del servicio. Revisar minimización y acceso a datos de menores en respuestas, registros y eventos.

Outbox requiere que negocio e inserción compartan transacción; el relay solo publica después de commit, con ID estable, reintentos y entrega al menos una vez. El consumidor debe deduplicar de forma atómica con su efecto y manejar desorden mediante versión o clave acordada. `OutboxJdbc` obtiene conexión desde el DataSource; no se demuestra integración transaccional Spring automática. [MPC-577](https://axel-alex.atlassian.net/browse/MPC-577) sigue pendiente. No se demuestra exactly-once ni compatibilidad Avro del transporte.

| Prioridad | Decisión / dependencia | Responsables | Estado |
| --- | --- | --- | --- |
| Alta | PEO-IDN: hecho, revisión, clave, envelope, formato y migración del archivo compartido | PEO + IDN | PENDING APPROVAL; bloquea integración contradictoria |
| Alta | Identidad de servicio y tenant, roles, privacidad de menores | Seguridad + A + B | PENDING APPROVAL |
| Alta | Atomicidad Outbox compartido y pruebas con broker | Plataforma + productores, MPC-577 | NOT VERIFIED |
| Alta | Eventos ACA y requisitos de C; tópicos y campos | ACA + C + consumidores | PENDING APPROVAL |
| Media | Errores gRPC, rangos de versión y paginación | ACA + consumidores | PENDING APPROVAL |

## Evidencia reproducible

En Windows PowerShell se usaron herramientas ya existentes en `%TEMP%`: Avro Tools 1.12.2, `protoc` 31.1 y paquetes Python `fastavro`, `PyYAML`, `openapi-spec-validator`. La ruta IDN proviene de la rama remota local, no de la rama PEO:

```powershell
$d = Join-Path $env:TEMP 'mpc570-validation'
New-Item -ItemType Directory -Force -Path $d | Out-Null
git show origin/feat/MPC-87-idn-account-creation:libs/contracts/avro/mp.b.persona.v1.avdl | Set-Content -Encoding utf8 (Join-Path $d 'idn.avdl')
java -jar "$env:TEMP\mpc569-avro\avro-tools.jar" idl libs/contracts/avro/mp.b.persona.v1.avdl "$d\peo.avpr"
java -jar "$env:TEMP\mpc569-avro\avro-tools.jar" idl libs/contracts/avro/mp.aca.estructura.v1.avdl "$d\aca.avpr"
java -jar "$env:TEMP\mpc569-avro\avro-tools.jar" idl "$d\idn.avdl" "$d\idn.avpr"
$env:PYTHONPATH="$env:TEMP\mpc569-python;$env:TEMP\mpc567-python"
python libs/contracts/validation/module-b-check.py "$d\peo.avpr" "$d\aca.avpr" "$d\idn.avpr"
New-Item -ItemType Directory -Force -Path "$d\java" | Out-Null
& "$env:TEMP\mpc568-generated\protoc.exe" --version
& "$env:TEMP\mpc568-generated\protoc.exe" -I libs/contracts/proto --descriptor_set_out="$d\aca.pb" --java_out="$d\java" libs/contracts/proto/academic-service/v1/academic-service.proto
```

Resultado real: tres IDL compilados; OpenAPI válido con nueve IDs únicos; dos round trips Avro; adición opcional con default aceptada; IDN como lector, cambio de tipo y campo obligatorio sin default rechazados; descriptor y Java generados por protoc 31.1. La primera invocación Python aislada no pudo importar fastavro de la carpeta temporal; la ejecución con acceso a esos paquetes pasó. Estas pruebas no son una prueba de broker, cliente, seguridad o compatibilidad universal. OpenAPI Generator y build completo no se ejecutaron en esta validación; Spotless global tiene fallo previo documentado en sample-service y no se modificó.

## Estado MPC-555

MPC-567: contrato OpenAPI elaborado y validado sintácticamente, integración y seguridad pendientes. MPC-568: proto elaborado y generación validada, transporte no implementado. MPC-569: IDL y catálogo elaborados y validados sintácticamente, contratos propuestos sin aprobación general. MPC-570: pruebas y análisis completados con incompatibilidades y decisiones abiertas; integración funcional no verificada. MPC-555 no debe declararse terminada ni fusionarse con contratos contradictorios. La misma ruta `mp.b.persona.v1.avdl` difiere en PEO/contratos e IDN; reconciliar antes de integrar.
