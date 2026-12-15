# MPC-588: QA sintético en Learner Lab

El modo está desactivado por defecto. Solo después de aprobación expresa de seguridad y del
despliegue se permite establecer `MODULE_B_LAB_QA_APPROVED=true`. Solo acepta QA y los cuatro
roles ECS iguales al `LabRole` de la cuenta destino. 77 no adjunta políticas. El rol compartido
permite acceso cruzado a secretos: no ofrece aislamiento entre PEO, ACA y otras tareas de LabRole.
La identidad de despliegue accede directamente al estado 79, que contiene contraseñas; tampoco
hay separación entre operador y recuperación. Usar únicamente datos sintéticos, restringir y
auditar operadores, planes y logs, revisar permisos efectivos, red privada, TLS y backups. PEO
mantiene cifrado y autoridad; Kafka y gRPC permanecen deshabilitados. La simulación IAM no prueba
políticas de recursos ni acceso efectivo. Si se exige recuperación independiente, usar el modo
estricto con roles de estado y recuperación aprobados o una cuenta con IAM administrable.

## Primera etapa: plataforma compartida

En `MOD-B-QA` ya se indicaron `AWS_REGION=us-east-1`, `PERMITIR_DESPLIEGUE_AWS=false`, y los
secrets `AWS_ACCOUNT_ID`, `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `AWS_SESSION_TOKEN`,
`FIRST_ADMINISTRATOR_PASSWORD`, `LOAD_PASSWORD`. Confirmar privadamente que la cuenta coincide con
`178299613257` y renovar las credenciales de sesión. Con `MODULE_B_DEPLOY` ausente o `false`, el CD
existente prepara backend compartido, ECR y la plataforma A en el laboratorio B. No despliega las
capas C. Tras revisión y autorización, establecer `PERMITIR_DESPLIEGUE_AWS=true` y ejecutar desde
`qa` (no desde esta rama):

```bash
gh workflow run cd.yml -R MentoraPredict/mentorapredict-services --ref qa \
  -f servicio=ALL-SERVICES -f laboratorio=B
```

El CD solo despliega QA desde `refs/heads/qa`. La versión de `qa` debe incorporar previamente el
cambio B revisado para la segunda etapa. Revisar outputs, RDS aprobada con backup, bastión SSM,
TLS, listener y JWKS/issuer/audiencia alcanzables; no asumir que el issuer de ejemplo funciona.

## Backend 79: bootstrap manual después de aprobación

El CD no crea este backend. Los comandos siguientes crean recursos y sustituyen políticas: no
ejecutarlos sin autorización. Confirmar previamente que el rol actual puede recuperar y administrar
la clave incluso al expirar la sesión; la política restringe KMS al rol indicado y puede bloquear
administradores. No se crea una identidad de recuperación separada. La región siguiente es us-east-1.

```bash
export AWS_REGION=us-east-1
export AWS_ACCOUNT_ID=178299613257
export MODULE_B_STATE_BUCKET="mentora-b79-178299613257-us-east-1"
export MODULE_B_LAB_DEPLOY_ROLE_ARN="arn:aws:iam::178299613257:role/voclabs"
aws sts get-caller-identity --query '{Account:Account,Arn:Arn}'
python3 .github/scripts/module_b_lab_policies.py --account "$AWS_ACCOUNT_ID" \
  --bucket "$MODULE_B_STATE_BUCKET" --operator-role "$MODULE_B_LAB_DEPLOY_ROLE_ARN" \
  --out /tmp/mentora-b79-lab-policies
export MODULE_B_STATE_KMS_KEY_ARN="$(aws kms create-key --description 'Module B QA state' --query KeyMetadata.Arn --output text)"
aws s3api create-bucket --bucket "$MODULE_B_STATE_BUCKET" --region "$AWS_REGION"
aws s3api put-bucket-versioning --bucket "$MODULE_B_STATE_BUCKET" --versioning-configuration Status=Enabled
aws s3api put-public-access-block --bucket "$MODULE_B_STATE_BUCKET" --public-access-block-configuration BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true
aws s3api put-bucket-encryption --bucket "$MODULE_B_STATE_BUCKET" --server-side-encryption-configuration "{\"Rules\":[{\"ApplyServerSideEncryptionByDefault\":{\"SSEAlgorithm\":\"aws:kms\",\"KMSMasterKeyID\":\"$MODULE_B_STATE_KMS_KEY_ARN\"},\"BucketKeyEnabled\":true}]}"
aws s3api put-bucket-policy --bucket "$MODULE_B_STATE_BUCKET" --policy file:///tmp/mentora-b79-lab-policies/bucket.json
aws kms put-key-policy --key-id "$MODULE_B_STATE_KMS_KEY_ARN" --policy-name default --policy file:///tmp/mentora-b79-lab-policies/kms.json
```

Confirmar disponibilidad global del nombre de bucket y que la identidad del CD sea el rol exacto
indicado: la sesión local observada usa `voclabs`, pero no demuestra la identidad de GitHub. No
conceder acceso al estado a `LabRole`. El preflight verifica identidad, bucket y clave separados,
KMS de cliente, versionado, bloqueo público, TLS, políticas restrictivas y permisos S3/KMS,
incluido lockfile. Después de cualquier interrupción inspeccionar recursos antes de repetir.

## Segunda etapa: configuración B

En `MOD-B-QA`, después de aprobar la excepción, asignar variables `MODULE_B_LAB_QA_APPROVED=true`,
`MODULE_B_LAB_DEPLOY_ROLE_ARN` con el ARN verificado del operador, `MODULE_B_STATE_BUCKET` y
`MODULE_B_STATE_KMS_KEY_ARN` con los valores del bootstrap, y finalmente `MODULE_B_DEPLOY=true`.
No se usan `MODULE_B_STATE_ROLE_ARN` ni `MODULE_B_STATE_RECOVERY_ROLE_ARN` en este modo. Crear el
secret `MODULE_B_CONFIG` siguiendo el JSON y el bloque `bootstrap` de
[MODULE-B-DEPLOY.md](MODULE-B-DEPLOY.md): usar `LabRole` en los cuatro ARN, incluir el secreto
master de RDS, outputs reales de 40/60, writer y SG, issuer/JWKS/audiencia reales, y digests
inmutables de PEO/ACA publicados desde el código. Los nombres de los cuatro secretos de base y la
autoridad se indican en `bootstrap`; sus valores no van en el JSON. Es obligatoria la declaración
de instalación nueva y escritores detenidos. No fijar los booleanos sin verificar las condiciones.

La publicación B requiere `MODULE_B_DEPLOY=true`, pero el primer preflight también requiere que
existan los digests. Para resolver esa dependencia, después de aprobar la creación de repositorios,
ejecutar desde WSL en el checkout que se vaya a publicar, sin imprimir las credenciales exportadas:

```bash
eval "$(aws configure export-credentials --format env)"
export ENTORNO=qa AWS_REGION=us-east-1 AWS_ACCOUNT_ID=178299613257
export PERMITIR_DESPLIEGUE_AWS=true MODULE_B_DEPLOY=true
python3 .github/scripts/deploy-environment.py registry
```

El comando prepara el backend compartido y repositorios, no ejecuta el despliegue B. Publicar a
continuación cada imagen desde una ejecución CD de `qa` con build y escaneo exitosos, usando su ID:

```bash
gh workflow run publish-image-manual.yml -R MentoraPredict/mentorapredict-services --ref qa \
  -f run_id="$CD_RUN_ID" -f service=people-service -f laboratorio=B
gh workflow run publish-image-manual.yml -R MentoraPredict/mentorapredict-services --ref qa \
  -f run_id="$CD_RUN_ID" -f service=academic-service -f laboratorio=B
```

Consultar los digests ECR por etiqueta `sha-<commit>` y confirmar que corresponden al código de
`qa`; introducirlos en `MODULE_B_CONFIG`. Revisar evidencia y planes sensibles antes del CD.
Los artefactos de esa ejecución deben seguir disponibles; ver [BUILD-IMAGES.md](BUILD-IMAGES.md).
