# CD del módulo B

Para Learner Lab con datos exclusivamente sintéticos existe una excepción explícita de QA,
deshabilitada por defecto. Sus garantías reducidas, aprobación y bootstrap están en
[MODULE-B-LAB-QA.md](MODULE-B-LAB-QA.md). El modo estricto descrito a continuación sigue siendo
el predeterminado.

El CD compartido prepara los repositorios inmutables `people-service` y `academic-service` y
publica sus imágenes por digest solo cuando B está habilitado en el laboratorio. Al desactivarlo,
conserva los repositorios de B ya gestionados, sin destruirlos.
En QA, `MODULE_B_DEPLOY=true` habilita la secuencia 77 → 79 → 84 después de desplegar la
plataforma compartida. Un valor vacío o `false` conserva el comportamiento previo; otros valores
fallan. Producción B permanece bloqueada porque 84 es una composición de QA; la aprobación de
producción y el despliegue de A no cambian. No se ejecuta 78.

[`module_b_preflight.py`](scripts/module_b_preflight.py) valida las entradas antes de modificar
recursos y la autoridad antes de 84; el CD también consulta secretos, simula permisos IAM, comprueba ECR y
contrasta el digest con el código. La simulación IAM no demuestra por sí sola las políticas de
recursos o KMS. Después, un túnel SSM conserva el hostname y verifica TLS de RDS antes de 79;
tras 79 ejecuta Flyway sin arrancar servicios, exige el contador ya aprovisionado y, tras 84, estabilidad ECS, digest,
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

Para una instalación nueva, sustituir `service_secret_arns` y `crypto_secret_arn` por:

```json
"bootstrap": {
  "new_installation": true,
  "writers_stopped": true,
  "max_encryptions": 1000000,
  "crypto_secret_name": "qa/module-b/peo-crypto",
  "service_secret_names": {
    "PEO": {"runtime": "qa/module-b/peo-runtime", "migration": "qa/module-b/peo-migration"},
    "ACA": {"runtime": "qa/module-b/aca-runtime", "migration": "qa/module-b/aca-migration"}
  }
}
```

Las dos declaraciones booleanas son responsabilidad del operador: verificar que no hay otros
escritores ni despliegues PEO fuera del estado ECS conocido, ni una restauración pendiente. El CD
crea solo secretos DB ausentes antes de 77, ejecuta 79 y Flyway y después crea la autoridad nueva y
su contador. Tras crearla, actualiza 77 con su ARN antes de 84 para que sus outputs reflejen la
configuración definitiva. Los roles deben permitir leer los ARN resultantes (incluido el sufijo generado por AWS);
se comprueban antes de 84. Si la autoridad ya existe, no se crea otra y se comprueba el contador. Si
un secreto DB falta después de existir el estado 79 o la autoridad, el CD falla sin reemplazarlo.
Tras el primer despliegue, cambiar a la configuración de actualización con los seis ARN reales y
retirar `bootstrap`. No borrar ni recrear secretos para forzar un reintento.

Antes del primer despliegue, el propietario IAM debe autorizar `secretsmanager:GetSecretValue` a cada
rol de ejecución sobre sus dos secretos y al rol de tarea PEO sobre la autoridad. Para nombres aún no
creados puede delimitar cada recurso con el nombre exacto seguido de `-??????`, correspondiente al
sufijo de seis caracteres que añade Secrets Manager; no usar acceso indiscriminado a secretos. Si
se emplea una clave KMS administrada por el cliente, aprobar también `kms:Decrypt` y la política de
la clave para Secrets Manager. El rol de despliegue necesita crear y leer estos secretos, actualizar
la autoridad inicial, asumir el rol de estado y consultar/actualizar los servicios ECS para rollback.
Mantener bloqueadas las rotaciones y restauraciones durante el despliegue y cualquier rollback.

Si se interrumpe la creación de la autoridad, un secreto pendiente o un contador inconsistente
detienen el CD: no se reinicializan automáticamente. Mantener escritores detenidos e investigar con
el protocolo de recuperación criptográfica; la falta de respuesta de AWS no demuestra si una
operación se completó. El CD no detecta restauraciones de PostgreSQL ni sustituye la barrera y la
rotación exigidas en ese protocolo.

## Prerrequisitos bloqueantes

### Estado aislado de 79 — aprovisionamiento MPC-560

El estado de 79 contiene contraseñas. Antes de habilitar B, asignar en el entorno GitHub QA las
variables `MODULE_B_STATE_BUCKET`, `MODULE_B_STATE_KMS_KEY_ARN`, `MODULE_B_STATE_ROLE_ARN` y
`MODULE_B_STATE_RECOVERY_ROLE_ARN`. El bucket y la clave KMS administrada por el cliente deben ser
distintos de los compartidos, en la cuenta y región destino; los dos roles deben ser distintos entre
sí y del rol de despliegue. El rol de despliegue debe poder asumir exclusivamente el rol de estado
mediante `sts:AssumeRole`; su trust policy debe identificar ese rol de despliegue. El rol de
recuperación es una identidad administrativa separada, para recuperación supervisada. Quien pueda
asumir el rol de estado también puede acceder a este: controlar la delegación y auditarla.

El operador de MPC-560 necesita permisos Learner Lab para crear clave KMS, bucket y políticas, crear
o administrar ambos roles IAM y su trust policy, y autorizar `iam:SimulatePrincipalPolicy`. Verificar
primero las restricciones del laboratorio; si no permite crear roles o políticas, interviene su
administrador. Con una clave y roles aprobados ya creados, el bootstrap existente prepara un bucket
nuevo (no reutilizar el compartido):

```powershell
./infra/terraform/compositions/00-bootstrap/bootstrap-learner-lab.ps1 -Bucket <bucket-79> -KmsKeyId <arn-kms-79> -Region <region>
aws s3api get-bucket-versioning --bucket <bucket-79>
aws s3api get-bucket-encryption --bucket <bucket-79>
aws s3api get-public-access-block --bucket <bucket-79>
aws kms describe-key --key-id <arn-kms-79>
```

Para generar políticas completas sin conectarse a AWS, ejecutar en Linux con identificadores
aprobados (el directorio de salida debe no existir):

```bash
python3 .github/scripts/module_b_backend_policies.py --account "$AWS_ACCOUNT_ID" --region "$AWS_REGION" \
  --bucket "$MODULE_B_STATE_BUCKET" --key "$MODULE_B_STATE_KMS_KEY_ARN" \
  --deploy-role "$DEPLOY_ROLE_ARN" --state-role "$MODULE_B_STATE_ROLE_ARN" \
  --recovery-role "$MODULE_B_STATE_RECOVERY_ROLE_ARN" --out /tmp/mentora-b79-policies
```

Crear previamente ambos roles y la clave dedicada con permisos del administrador; instalar
`trust-state.json` en el rol de estado, `deploy-assume.json` en el rol de despliegue,
`state-role.json` en el rol de estado y `recovery-role.json` en el de recuperación. Con ambos roles
ya existentes, revisar e instalar `bucket.json` y `kms.json` mediante los comandos de abajo. El rol
de recuperación necesita una trust policy separada, revisada por el propietario IAM. Las políticas
generadas no amplían los permisos A/C y el rol de estado no puede borrar el archivo de estado.

Con los nombres de rol correspondientes a los ARN anteriores, los comandos de instalación son:

```bash
aws iam update-assume-role-policy --role-name "$B_STATE_ROLE_NAME" --policy-document file:///tmp/mentora-b79-policies/trust-state.json
aws iam put-role-policy --role-name "$DEPLOY_ROLE_NAME" --policy-name mentora-b79-assume --policy-document file:///tmp/mentora-b79-policies/deploy-assume.json
aws iam put-role-policy --role-name "$B_STATE_ROLE_NAME" --policy-name mentora-b79-state --policy-document file:///tmp/mentora-b79-policies/state-role.json
aws iam put-role-policy --role-name "$B_RECOVERY_ROLE_NAME" --policy-name mentora-b79-recovery --policy-document file:///tmp/mentora-b79-policies/recovery-role.json
aws s3api put-bucket-policy --bucket "$MODULE_B_STATE_BUCKET" --policy file:///tmp/mentora-b79-policies/bucket.json
aws kms put-key-policy --key-id "$MODULE_B_STATE_KMS_KEY_ARN" --policy-name default --policy file:///tmp/mentora-b79-policies/kms.json
```

La última política reserva la administración de la clave al rol de recuperación; comprobar antes que
se puede asumir. Las políticas generadas deben revisarse contra las restricciones de Learner Lab y
los permisos ya existentes: no sustituyen las políticas de ejecución ECS ni los permisos A/C.

El bootstrap **no** configura el aislamiento de roles. El administrador debe añadir a la política
del bucket un `Deny` con `Principal: "*"`, `Action: "s3:*"`, recursos del bucket y `bucket/*`, y
condición `StringNotEquals` de `aws:PrincipalArn` con exactamente los ARN de estado y recuperación;
conservar además el `Deny` existente de `aws:SecureTransport=false`. La política de la clave debe
incluir el mismo `Deny` de otros roles para `kms:*` y recurso `*`, y permitir explícitamente a ambos
roles las acciones KMS necesarias. Revisar acceso de recuperación **antes** de aplicar estas políticas:
un error puede bloquear también al administrador. No usar políticas que permitan acceso a otros roles.

El rol de estado requiere IAM de lectura de configuración y políticas del bucket, `s3:ListBucket`,
`GetObject`/`PutObject` sobre `79-modulo-b-databases/terraform.tfstate` y también `DeleteObject` sobre su
`.tflock`; verificar la clave exacta en `STATE_KEYS` del repositorio. Añadir `kms:DescribeKey`,
`kms:GetKeyPolicy`, `kms:Encrypt`, `kms:Decrypt` y `kms:GenerateDataKey` sobre la clave exclusiva.
El rol de despliegue necesita leer la clave compartida y simular esas autorizaciones IAM. Instalar
las políticas aprobadas con `aws s3api put-bucket-policy --bucket <bucket-79> --policy file://<politica-bucket.json>`,
`aws kms put-key-policy --key-id <arn-kms-79> --policy-name default --policy file://<politica-kms.json>`
y `aws iam put-role-policy --role-name <rol-estado> --policy-name <nombre> --policy-document file://<politica-rol.json>`.
Estos comandos son para MPC-560; no se ejecutan en el CD. El preflight asume el rol y verifica
identidad, región, versionado, bloqueo público, SSE-KMS, políticas y permisos de estado y bloqueo;
si falta algo detiene el despliegue antes de `apply`. La simulación no prueba acceso efectivo ni
sustituye verificar en QA la trust policy, los permisos de recuperación y las restricciones AWS.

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

En actualizaciones, la base `people` debe tener una fila activa con la misma referencia, época y
límite de la autoridad. Solo el bootstrap de una instalación nueva crea su primera fila; el CD nunca
reinicia contadores existentes. Si la base o roles ya existen, el DBA debe acordar su importación
en el estado 79 y revisar historial de migraciones; 79 no adopta recursos automáticamente. Una
ejecución sin contador válido se detiene después de 79 y antes de 84: 77/79 ya pueden haber cambiado
y requieren revisión antes de reintentar.

Para una **instalación nueva solamente**, después de 79 y de ejecutar las migraciones PEO mediante
Flyway con `peo_migrator`, un administrador puede inicializar la autoridad y el contador sin exponer
la clave en argumentos ni archivos:

```bash
python3 .github/scripts/bootstrap-module-b-crypto.py --account "$AWS_ACCOUNT_ID" --region "$AWS_REGION" \
  --host "$RDS_WRITER_HOST" --bastion "$SSM_INSTANCE_ID" \
  --migration-secret-arn "$PEO_MIGRATION_SECRET_ARN" --secret-name "$NEW_PEO_AUTHORITY_NAME" \
  --limit 1000000 --writers-stopped --new-installation
```

El operador confirma que todos los escritores están detenidos y que se trata de una instalación
nueva; esas opciones no comprueban esas condiciones. Exige V5 en el historial Flyway y tabla de
contadores vacía; crea un secreto nuevo con escritura deshabilitada, inserta un contador y activa
la autoridad después del commit. El ARN devuelto debe incluirse en `MODULE_B_CONFIG` y la política
del rol PEO debe permitir leerlo. Requiere SSM, Docker Linux, TLS verificado, permisos de lectura
del secreto migrador y creación/escritura en Secrets Manager. Si falla o se interrumpe, mantener
escritores detenidos, investigar el secreto y el estado del contador; nunca reiniciar, borrar ni
reutilizar la referencia. Esta herramienta no sirve para rotación ni recuperación y no conserva
claves históricas: seguir el protocolo de recuperación enlazado arriba.

Los PR [#89](https://github.com/MentoraPredict/mentorapredict-services/pull/89) y
[#107](https://github.com/MentoraPredict/mentorapredict-services/pull/107) establecen el CD
compartido de A y el alcance acotado de C; ninguno acredita el despliegue de B.

## Rollback

Antes de habilitar una futura orquestación, conservar digests aprobados, configuración, estados y
backups verificables. Ante una regresión, detener el tráfico B y restaurar el digest y configuración
previamente aprobados mediante un plan revisado. Una reversión de código no revierte migraciones,
secretos ni datos: coordinar recuperación de base y Flyway con el DBA; no destruir estados ni
recursos compartidos. Este procedimiento no ha sido ensayado en AWS.

Si falla 84 o su readiness, el CD intenta volver a las definiciones ECS anteriores. Antes exige que
la definición PEO anterior use la misma autoridad y que el secreto no haya cambiado durante el
despliegue. Si no se cumple, detiene el rollback automático para revisión. No revierte migraciones,
secretos, estados Terraform ni contadores; tras un rollback revisar el drift antes del siguiente plan.
