# CD del módulo B: integración pendiente

El CD compartido prepara los repositorios inmutables `people-service` y `academic-service` cuando
existen sus Dockerfiles, y su flujo existente construye, examina y publica imágenes por digest.
Esto no despliega PEO ni ACA. Si `MODULE_B_DEPLOY` tiene un valor distinto de vacío o `false`,
`apply` falla antes de contactar AWS: la orquestación de B aún no está implementada. El control
es deliberadamente imposible de habilitar mediante una variable; requiere completar y revisar
la implementación. El CD de A y la aprobación existente de producción no cambian.

## Prerrequisitos bloqueantes

* PEO incluye un proveedor opcional de Secrets Manager y PostgreSQL; 77/84 aceptan su referencia
  y política optativa, pero el CD aún no los orquesta. La recuperación exige detener y drenar todos
  los escritores y rotar material y época según [el protocolo](../infra/local/modulo-b/CRYPTO-LOCAL.md#distributed-postgresql-work-in-progress).
  La ruta ALB a PEO usa HTTP. No utilizar datos reales hasta aprobar el transporte y la operación.
* Identificar una RDS aprobada, con backups, roles y estados protegidos; el runner debe alcanzar su
  writer privado conservando el nombre de host para `verify-full`. El túnel local existente no
  demuestra que el proveedor PostgreSQL en el contenedor Terraform pueda hacerlo.
* Preparar cuatro secretos distintos en Secrets Manager, el secreto administrador y roles ECS;
  verificar permisos efectivos de ejecución, KMS, red y acceso, sin registrar valores. Terraform 79
  mantiene contraseñas en estado y planes, que requieren cifrado, bloqueo y acceso restringido.
* Verificar que el digest publicado corresponde al build escaneado y que 84 reciba las imágenes
  ECR correctas como `PEO` y `ACA`. Usar `/app/rds-ca.pem`, comprobar la CA, la identidad del
  writer y las conexiones de aplicación y Flyway. Comprobar issuer, audiencia y JWKS HTTPS,
  DNS/egress, reglas de red, enrutamiento, migraciones y readiness real de ambas tareas.
* Mantener relays Kafka y gRPC desactivados. La composición 78 no tiene topics aprobados y el
  broker compartido es plaintext; requiere listener TLS autenticado y contratos/ACL aprobados
  antes de ejecutarse. No inferir aprobación de que el mapa actual esté vacío.

## Orden previsto, no automatizado

1. Verificar plataforma compartida, ECR y digests, roles, secretos, CA, red y respaldos.
2. En estados separados y protegidos, configurar 77 con los secretos y roles existentes y revisar
   sus políticas; no adjuntarlas sin autorización del propietario IAM.
3. Configurar 79 con los mismos secretos y acceso privado verificado; revisar historial Flyway,
   roles, grants y plan protegido antes de cualquier cambio.
4. Mantener 78 sin ejecutar mientras no exista broker TLS autenticado y contratos aprobados; no es
   dependencia de arranque de 84 con relays apagados.
5. Tras resolver cifrado y conectividad, pasar a 84 los outputs de 77, digests, endpoints y CA;
   verificar que ambas tareas alcancen estabilidad y readiness, además de la ruta PEO y JWT.

Los PR [#89](https://github.com/MentoraPredict/mentorapredict-services/pull/89) y
[#107](https://github.com/MentoraPredict/mentorapredict-services/pull/107) establecen el CD
compartido de A y el alcance acotado de C; ninguno acredita el despliegue de B.

## Rollback

Antes de habilitar una futura orquestación, conservar digests aprobados, configuración, estados y
backups verificables. Ante una regresión, detener el tráfico B y restaurar el digest y configuración
previamente aprobados mediante un plan revisado. Una reversión de código no revierte migraciones,
secretos ni datos: coordinar recuperación de base y Flyway con el DBA; no destruir estados ni
recursos compartidos. Este procedimiento no ha sido ensayado en AWS.
