# CD del módulo B

El CD compartido prepara los repositorios inmutables `people-service` y `academic-service` cuando
existen sus Dockerfiles, y su flujo existente construye, examina y publica imágenes por digest.
En QA, `MODULE_B_DEPLOY=true` habilita la secuencia 77 → 79 → 84 después de desplegar la
plataforma compartida. Un valor vacío o `false` conserva el comportamiento previo; otros valores
fallan. Producción B permanece bloqueada porque 84 es una composición de QA; la aprobación de
producción y el despliegue de A no cambian. No se ejecuta 78.

[`module_b_preflight.py`](scripts/module_b_preflight.py) valida las entradas y la autoridad antes
de modificar recursos; el CD también consulta secretos, simula permisos IAM, comprueba ECR y
contrasta el digest con el código. La simulación IAM no demuestra por sí sola las políticas de
recursos o KMS. Después, un túnel SSM conserva el hostname y verifica TLS de RDS antes de 79;
tras 79 se exige el contador criptográfico ya aprovisionado y, tras 84, estabilidad ECS, digest,
salud de tareas y target group. La configuración no demuestra conectividad real hasta ejecutar QA.

## Configuración

En el entorno GitHub de QA, guardar `MODULE_B_CONFIG` como secreto JSON, sin contraseñas ni claves:

```json
{
  "service_secret_arns": {"PEO": {"runtime": "ARN", "migration": "ARN"}, "ACA": {"runtime": "ARN", "migration": "ARN"}},
  "master_secret_arn": "ARN", "crypto_secret_arn": "ARN", "crypto_kms_key_arn": "",
  "task_role_arns": {"PEO": "ARN", "ACA": "ARN"}, "execution_role_arns": {"PEO": "ARN", "ACA": "ARN"},
  "image_digests": {"PEO": "sha256:...", "ACA": "sha256:..."},
  "name_prefix": "qa", "cluster_arn": "ARN", "vpc_id": "vpc-...", "vpc_cidr_block": "10.0.0.0/16",
  "private_subnet_ids": ["subnet-...", "subnet-..."], "database_host": "writer.example.internal",
  "database_security_group_id": "sg-...", "alb_listener_arn": "ARN", "alb_security_group_id": "sg-...",
  "oidc_issuer_uri": "https://issuer.example", "oidc_jwk_set_uri": "https://issuer.example/jwks",
  "oidc_audience": "mentora-api", "https_egress_cidr": "10.0.0.0/16"
}
```

Sustituir todos los marcadores. Los seis ARN de secretos y cuatro roles deben ser distintos y de la
cuenta/región de destino. Las imágenes deben existir en repositorios inmutables con etiqueta `sha-`
que corresponda al código y digest indicados. Los roles ya deben tener permisos efectivos: el CD
no adjunta políticas. El runner requiere IAM `SimulatePrincipalPolicy`, Secrets Manager, KMS,
SSM, ECR y Terraform; el bastión necesita alcanzar el writer. El túnel requiere Linux y Docker host
network. El CD comprueba que VPC, subredes, cluster y ALB coincidan con la plataforma compartida.

## Prerrequisitos bloqueantes

* PEO incluye un proveedor opcional de Secrets Manager y PostgreSQL. La recuperación exige detener y drenar todos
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

## Orden y primera puesta en marcha

1. Verificar plataforma compartida, ECR y digests, roles, secretos, CA, red y respaldos.
2. En estados separados y protegidos, configurar 77 con los secretos y roles existentes y revisar
   sus políticas; no adjuntarlas sin autorización del propietario IAM.
3. Configurar 79 con los mismos secretos y acceso privado verificado; revisar historial Flyway,
   roles, grants y plan protegido antes de cualquier cambio.
4. Mantener 78 sin ejecutar mientras no exista broker TLS autenticado y contratos aprobados; no es
   dependencia de arranque de 84 con relays apagados.
5. Tras resolver cifrado y conectividad, pasar a 84 los outputs de 77, digests, endpoints y CA;
   verificar que ambas tareas alcancen estabilidad y readiness, además de la ruta PEO y JWT.

Antes de ejecutar el CD, la base `people` debe tener la migración V5 aplicada y una fila activa
aprovisionada por el administrador con la misma referencia, época y límite de la autoridad. El CD
no crea ni reinicia contadores. Si la base o roles ya existen, el DBA debe acordar su importación
en el estado 79 y revisar historial de migraciones; 79 no adopta recursos automáticamente. Una
primera ejecución sin contador se detiene después de 79 y antes de 84: 77/79 ya pueden haber
cambiado y requieren revisión antes de reintentar.

Los PR [#89](https://github.com/MentoraPredict/mentorapredict-services/pull/89) y
[#107](https://github.com/MentoraPredict/mentorapredict-services/pull/107) establecen el CD
compartido de A y el alcance acotado de C; ninguno acredita el despliegue de B.

## Rollback

Antes de habilitar una futura orquestación, conservar digests aprobados, configuración, estados y
backups verificables. Ante una regresión, detener el tráfico B y restaurar el digest y configuración
previamente aprobados mediante un plan revisado. Una reversión de código no revierte migraciones,
secretos ni datos: coordinar recuperación de base y Flyway con el DBA; no destruir estados ni
recursos compartidos. Este procedimiento no ha sido ensayado en AWS.
