# QA: first start of a laboratory

How to bring up QA in an empty AWS Academy Learner Lab, in order. Each step says what to run, how to
check it and where the detail of the layer is. It ends with `identity-service`, `tenant-service`,
`audit-service` and the web published through API Gateway, without a domain.

**Verification state:** this guide has not yet been followed from start to end in an empty
laboratory. Treat every command as unverified until someone runs it, then record the result in the
"State" line of the step. What was tried before, on its own, is noted in the same line.

**A merge into `qa` does all of this by itself** once its GitHub environment is configured: see
[continuous delivery](../../.github/DEPLOY.md). Follow this guide to do it from a machine, or to
understand and repair a step.

## Before you start

### Limits of the laboratory

Observed, or taken from the instructions of the laboratory. Check them again in yours.

| Topic | Limit |
| --- | --- |
| Persistence | Resources stay between sessions. **Reset** deletes everything; spending the budget can disable the account and lose it too. |
| Budget | The figure can lag. NAT gateways, VPNs and customer managed KMS keys keep charging after the session ends. |
| Regions | Only `us-east-1` and `us-west-2`. The project uses `us-east-1`. |
| IAM | No users, groups or custom roles. Use `LabRole` and `LabInstanceProfile`. The GitHub OIDC provider could not be created. |
| ECR | `LabRole` can only read. Pushing needs an identity with write access. |
| S3 | A policy of the organisation denies reading the Object Lock setting, so Terraform cannot manage the state bucket: a script creates it. |
| Not offered | Amazon MSK, Amazon MQ and CloudFront. |

### Tools

Git, AWS CLI v2 with the Session Manager plugin, Terraform 1.10 or newer in the 1.x series (1.11 for
`n8n`), Docker and JDK 21. Commands are for PowerShell and start at the repository root.

### Credentials of the session

They expire with the session: repeat this every time. Copy them from the laboratory into the current
terminal only.

```powershell
$env:AWS_ACCESS_KEY_ID     = "<from the laboratory>"
$env:AWS_SECRET_ACCESS_KEY = "<from the laboratory>"
$env:AWS_SESSION_TOKEN     = "<from the laboratory>"
$env:AWS_REGION            = "us-east-1"
aws sts get-caller-identity
```

The last command must answer with your laboratory account.

### Rules

- This repository is public. Never commit credentials, account IDs, state, plans, `backend.hcl` or
  `*.tfvars`; Git ignores the last four.
- Read every plan before applying it, and check the budget before creating resources that charge.

## Steps

| Step | What it creates | Today |
| --- | --- | --- |
| [1](#1-terraform-state) | Bucket of the Terraform state | Can be done |
| [2](#2-image-repositories-and-images) | Image repositories and images | Can be done |
| [3](#3-network) | Network | Can be done, with a warning |
| [4](#4-bastion) | Bastion | Can be done |
| [5](#5-ecs-cluster) | ECS cluster | Can be done |
| [6](#6-kafka-rabbitmq-and-eureka) | Kafka, RabbitMQ and Eureka | Written, never applied as a whole. Not needed to sign in |
| [7](#7-data-of-the-services) | RDS PostgreSQL of `identity-service`, Keycloak, `tenant-service` and `audit-service`, and Valkey | Written, never applied |
| [8](#8-secrets-and-database-roles) | Secrets, API key and database roles | Written, never run |
| [9](#9-identity-service-and-the-load-balancer) | `identity-service` and the internal ALB | Written, never applied |
| [10](#10-bucket-of-the-web-and-api-gateway) | S3 bucket of the web, API Gateway and authorizer | Written, never applied |
| [11](#11-keycloak-tenant-service-the-web-and-their-addresses) | Keycloak, `tenant-service`, `audit-service`, the web and their addresses | Written, never applied. Keycloak was run locally behind a stand-in of the gateway |
| [12](#12-first-sign-in-of-the-administrator) | First sign-in of the administrator | Written, never run |
| [13](#13-n8n) | `n8n` | Written, never applied. Not needed to sign in |

### How every Terraform step works

In the directory of the layer, create `backend.hcl` and the variables file, then:

```powershell
terraform init '-backend-config=backend.hcl'
terraform plan '-var-file=qa.tfvars' '-out=qa.tfplan'
terraform show -no-color qa.tfplan
terraform apply qa.tfplan
terraform output
```

The name of the variables file changes in some layers; each step says which. Every layer uses the
bucket of step 1 with its own `key`:

```hcl
# backend.hcl
bucket       = "<bucket of step 1>"
key          = "<key of the step>"
region       = "us-east-1"
encrypt      = true
kms_key_id   = "alias/mp-staging-estado-iac"
use_lockfile = true
```

Common values: `owner = "plataforma"`, `confidentiality = "interno"`, your budget code in
`cost_center` and the repository version in `infrastructure_version`. `00-bootstrap` and
`40-network` name them in Spanish, as their example files show.

### 1. Terraform state

Detail: [`00-bootstrap`](../terraform/compositions/00-bootstrap/README.md). **Do not apply that
composition in the laboratory**: create the key and run its script.

```powershell
$keyId = aws kms create-key --description "Terraform state" --query KeyMetadata.KeyId --output text
aws kms create-alias --alias-name alias/mp-staging-estado-iac --target-key-id $keyId
cd infra\terraform\compositions\00-bootstrap
.\bootstrap-learner-lab.ps1 -Bucket "<globally-unique-name>" -KmsKeyId "alias/mp-staging-estado-iac" -Region us-east-1
```

Check:

```powershell
aws s3api get-bucket-versioning --bucket <bucket>
aws s3api get-bucket-encryption --bucket <bucket>
aws s3api get-public-access-block --bucket <bucket>
aws s3api get-bucket-policy --bucket <bucket>
```

Expected: versioning `Enabled`, encryption `aws:kms`, the four public access blocks `true` and a
policy that denies requests without TLS. If the script stops after creating the bucket, inspect it
before trying again.

State: not verified. State locking has not been tested.

### 2. Image repositories and images

Detail: [`15-shared`](../terraform/compositions/15-shared/README.md) and
[image builds](../../.github/BUILD-IMAGES.md).

In `infra\terraform\compositions\15-shared`, copy `backend.hcl.example` to `backend.hcl`
(key `15-shared/terraform.tfstate`) and `shared.tfvars.example` to `shared.tfvars`, with:

```hcl
repositories = {
  "audit-service"    = { consumer_account_ids = [] }
  "eureka-server"    = { consumer_account_ids = [] }
  "identity-service" = { consumer_account_ids = [] }
  "keycloak"         = { consumer_account_ids = [] }
  "tenant-service"   = { consumer_account_ids = [] }
}
```

Apply it with `shared.tfvars`. Check:

```powershell
aws ecr describe-repositories --query "repositories[].repositoryName"
```

Then publish the images. There are two ways:

- **From GitHub:** configure the environment of your laboratory (`MOD-A-QA`, `MOD-B-QA` or
  `MOD-C-QA`) as [image builds](../../.github/BUILD-IMAGES.md#qa-publication-configuration) says. A
  push to `qa` publishes the images of the services it changes. The manual workflows appear only once
  their files are on the default branch.
- **From your machine**, from the repository root. It skips the security scan of the pipeline.

```powershell
$repository = aws ecr describe-repositories --repository-names eureka-server --query "repositories[0].repositoryUri" --output text
$registry = $repository.Split('/')[0]
aws ecr get-login-password | docker login --username AWS --password-stdin $registry
$tag = "sha-" + (git rev-parse --short=7 HEAD)
docker buildx build --platform linux/amd64 --provenance=false -f services/eureka-server/Dockerfile -t "${repository}:$tag" --push .
aws ecr describe-images --repository-name eureka-server --image-ids imageTag=$tag --query "imageDetails[0].imageDigest" --output text
```

Keep the digest of the last command for step 6. Tags are immutable: an existing one is never
overwritten. Repeat it for `identity-service` (step 9), `tenant-service` and `audit-service`
(step 11). Keycloak has
its own folder, with the realm it starts with (step 11):

```powershell
$repository = aws ecr describe-repositories --repository-names keycloak --query "repositories[0].repositoryUri" --output text
docker buildx build --platform linux/amd64 --provenance=false -t "${repository}:$tag" --push infra/keycloak
aws ecr describe-images --repository-name keycloak --image-ids imageTag=$tag --query "imageDetails[0].imageDigest" --output text
```

State: not verified. Earlier, a sample repository was created and a test image was pushed in a
laboratory. Publication from GitHub to a real account has not been tried.

### 3. Network

Detail: [`40-network`](../terraform/compositions/40-network/README.md). **Warning:** its README still
says that it is not ready to apply, because the AWS integration tests and the restrictions on
workload access are not complete. Accept that only for a laboratory without real data. The NAT
gateway charges while it exists.

In `infra\terraform\compositions\40-network`, copy `backend.hcl.example` to `backend.hcl`
(key `40-red/terraform.tfstate`) and `lab.tfvars.example` to `lab.tfvars`. Check that both zones
exist in your account:

```powershell
aws ec2 describe-availability-zones --query "AvailabilityZones[].ZoneName"
```

Apply it with `lab.tfvars`. Check:

```powershell
terraform output -raw vpc_id
terraform output -json subnet_ids_by_tier
aws ec2 describe-nat-gateways --filter "Name=vpc-id,Values=<vpc_id>" --query "NatGateways[].State"
```

Expected: a VPC ID, the subnets of each tier in the order of the zones, and `available`. The next
steps use these values.

State: not verified.

### 4. Bastion

Detail: [`57-connectivity`](../terraform/compositions/57-connectivity/README.md). It has no example
files. In `infra\terraform\compositions\57-connectivity`, create `backend.hcl`
(key `57-connectivity/terraform.tfstate`) and `lab.tfvars`:

```hcl
region                 = "us-east-1"
owner                  = "plataforma"
cost_center            = "<budget code>"
module                 = "a"
confidentiality        = "interno"
infrastructure_version = "<repository version>"
vpc_id                 = "<40-network: vpc_id>"
management_subnets = {
  "us-east-1a" = "<40-network: subnet_ids_by_tier.gestion, first>"
  "us-east-1b" = "<40-network: subnet_ids_by_tier.gestion, second>"
}
ami_id                = "<Amazon Linux 2023 AMI>"
instance_profile_name = "LabInstanceProfile"
```

The AMI, which includes the SSM agent:

```powershell
aws ssm get-parameter --name /aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-x86_64 --query Parameter.Value --output text
```

Apply it with `lab.tfvars`. Check, a few minutes later:

```powershell
terraform output -json instance_ids
aws ssm describe-instance-information --query "InstanceInformationList[].[InstanceId,PingStatus]"
aws ssm start-session --target <instance-id>
```

Expected: every instance `Online` and a session that opens.

State: not verified as written. The deployment was validated earlier in a laboratory, with one
session per instance.

### 5. ECS cluster

Detail: [`60-platform`](../terraform/compositions/60-platform/README.md). It has no example files. In
`infra\terraform\compositions\60-platform`, create `backend.hcl`
(key `60-platform/terraform.tfstate`) and `qa.tfvars`:

```hcl
region                 = "us-east-1"
owner                  = "plataforma"
cost_center            = "<budget code>"
confidentiality        = "interno"
infrastructure_version = "<repository version>"
vpc_id                 = "<40-network: vpc_id>"
subnet_ids             = ["<40-network: subnet_ids_by_tier.aplicacion, first>", "<second>"]
execution_role_arn     = "<ARN of LabRole>"
services               = {}
```

```powershell
aws iam get-role --role-name LabRole --query Role.Arn --output text
```

Check after applying:

```powershell
aws ecs describe-clusters --clusters (terraform output -raw cluster_name) --query "clusters[0].status"
```

Expected: `ACTIVE`. The cluster has no application service yet.

State: not verified.

### 6. Kafka, RabbitMQ and Eureka

Detail: [`62-brokers`](../terraform/compositions/62-brokers/README.md). Two EC2 instances, their
volumes and a load balancer charge. No authentication or TLS: do not use real data.

In `infra\terraform\compositions\62-brokers`, copy `backend.hcl.example` to `backend.hcl`
(key `62-brokers/terraform.tfstate`) and `qa.tfvars.example` to `qa.tfvars`. Fill it with the outputs
of steps 3 and 5, and with the digest of step 2 in `eureka`. `client_security_group_ids` stays empty
while no service exists. Apply it with `qa.tfvars`.

Check:

```powershell
terraform output
$cluster = "<60-platform: cluster_name>"
$services = (aws ecs list-services --cluster $cluster --query "serviceArns" --output text) -split '\s+'
aws ecs describe-services --cluster $cluster --services $services --query "services[].[serviceName,runningCount,desiredCount]"
```

Expected: broker addresses in the outputs, and as many running tasks as desired in every service.

State: not verified. The container settings of both brokers ran locally with Docker, and a
throwaway test in a laboratory showed that an instance joins ECS and that Kafka data survives
replacing it. This composition has not been applied.

To sign in to the web, step 6 can be skipped: go on with step 7.

### 7. Data of the services

Detail: [`66-identity-data`](../terraform/compositions/66-identity-data/README.md),
[`67-keycloak-data`](../terraform/compositions/67-keycloak-data/README.md),
[`64-tenant-data`](../terraform/compositions/64-tenant-data/README.md) and
[`63-audit-data`](../terraform/compositions/63-audit-data/README.md). Four RDS for PostgreSQL
databases and a Valkey node, all of which charge.

In `infra\terraform\compositions\66-identity-data`, copy `backend.hcl.example` to `backend.hcl` and
`qa.tfvars.example` to `qa.tfvars`, with the outputs of steps 3 and 4. Apply it with `qa.tfvars`.
Do the same in `67-keycloak-data`, `64-tenant-data` and `63-audit-data`.

Check:

```powershell
terraform output
```

Expected: the addresses of the databases, the endpoint of Valkey, their security groups and the
secret ARNs. Each database can take ten minutes or more.

State: not verified.

### 8. Secrets and database roles

It needs Docker running and the local image of `identity-service`, whose `openssl` generates the
signing key (`docker compose build identity-service`). From the repository root:

```powershell
.\infra\terraform\scripts\qa-identity-secrets.ps1 -ValkeySecretArn "<66: valkey_secret_arn>"
```

It asks for the temporary password of `adminmentorapredict` and prints the values that steps 9 and 10
need. It never prints a secret. Then create the roles of the database through the bastion:

```powershell
.\infra\terraform\scripts\qa-identity-database.ps1 -BastionInstanceId "<57: an instance id>" -DatabaseAddress "<66: database_address>" -MasterSecretArn "<66: database_master_secret_arn>"
```

Expected: `idn_app` and `idn_migrator`. Then the same for Keycloak; it asks for the temporary
password the administrator uses once in Keycloak:

```powershell
.\infra\terraform\scripts\qa-keycloak-secrets.ps1
.\infra\terraform\scripts\qa-keycloak-database.ps1 -BastionInstanceId "<57: an instance id>" -DatabaseAddress "<67: database_address>" -MasterSecretArn "<67: database_master_secret_arn>"
```

Expected: `keycloak`. And for `tenant-service`:

```powershell
.\infra\terraform\scripts\qa-tenant-secrets.ps1
.\infra\terraform\scripts\qa-tenant-database.ps1 -BastionInstanceId "<57: an instance id>" -DatabaseAddress "<64: database_address>" -MasterSecretArn "<64: database_master_secret_arn>"
```

Expected: `ten_app` and `ten_migrator`. And for `audit-service`, whose script also creates the key
that signs its checkpoints with the `openssl` of its local image (`docker compose build
audit-service`):

```powershell
.\infra\terraform\scripts\qa-audit-secrets.ps1
.\infra\terraform\scripts\qa-audit-database.ps1 -BastionInstanceId "<57: an instance id>" -DatabaseAddress "<63: database_address>" -MasterSecretArn "<63: database_master_secret_arn>"
```

Expected: `aud_app` and `aud_migrator`.

State: not verified.

### 9. `identity-service` and the load balancer

Publish the image of `identity-service` as in step 2.

In `infra\terraform\compositions\60-platform`, replace `qa.tfvars` with a copy of
`qa.tfvars.example` and fill it: the image by digest, the outputs of steps 3 and 7 and the ARNs of
step 8. Leave `IDN_WEB_ORIGINS` and the two sign-in addresses empty, delete the four `IDN_KEYCLOAK_*`
and `IDN_FIRST_ADMINISTRATOR_KEYCLOAK_USERNAME` lines of its environment for now, and leave the
blocks of Keycloak, `tenant-service` and `audit-service` commented. Apply it with `qa.tfvars`.

Check:

```powershell
$cluster = terraform output -raw cluster_name
$identity = (terraform output -json services | ConvertFrom-Json).'identity-service'.name
aws ecs describe-services --cluster $cluster --services $identity --query "services[].[serviceName,runningCount,desiredCount]"
terraform output -json alb
```

Expected: one running task. If a task stops, read its reason with `aws ecs describe-tasks` and its
log in CloudWatch. Reading the secrets with `LabRole` has not been verified.

State: not verified.

### 10. Bucket of the web and API Gateway

Create the bucket where the web is published, from the repository root:

```powershell
.\infra\terraform\scripts\qa-web-bucket.ps1 -Bucket "<globally-unique-name>"
```

Everything in it is public. Whether the laboratory allows a public bucket has not been verified.

Then the gateway. Detail: [`70-edge`](../terraform/compositions/70-edge/README.md). Build the package
of the authorizer:

```powershell
.\gradlew.bat :services:api-authorizer:lambdaZip
```

In `infra\terraform\compositions\70-edge`, copy `backend.hcl.example` to `backend.hcl` and
`qa.tfvars.example` to `qa.tfvars`, with the outputs of steps 3, 7, 8 and 9 and the `web_origin` of
the script. Apply it with `qa.tfvars`.

It publishes the API to the internet with no WAF in front of it: fictitious data only, and destroy it
when you are not using it.

Check:

```powershell
$url = terraform output -raw public_url
Invoke-RestMethod "$url/v1/login-methods"
Invoke-RestMethod "$url/oauth2/jwks"
curl.exe -i "$url/v1/roles"
```

Expected: the sign-in methods, one key, and `401` for the last one, which has no token.

State: not verified.

### 11. Keycloak, `tenant-service`, the web and their addresses

1. Publish the images of Keycloak, `tenant-service` and `audit-service` (step 2).
2. Publish the web from `mentorapredict-clients`, with the output `public_url` of `70-edge` and the
   name of the bucket. It needs the support for `WEB_BASE_PATH` of MPC-662:

```powershell
$env:VITE_API_BASE_URL = "<public_url>"
$env:WEB_BASE_PATH = "/qa/web/"
$env:WEB_BUCKET = "<bucket>"
pnpm --filter "@mentorapredict/web" build
python .github/scripts/publish-web.py upload
Remove-Item Env:VITE_API_BASE_URL, Env:WEB_BASE_PATH, Env:WEB_BUCKET
```

3. In `qa.tfvars` of `60-platform`:
   - Set `IDN_WEB_ORIGINS` to the output `origin` of `70-edge`, `IDN_SIGN_IN_CALLBACK_URL` to
     `<public_url>/v1/redirect-sign-ins/callback` and `IDN_SIGN_IN_RETURN_URLS` to
     `<public_url>/web/callback,mentorapredict://callback` (the web and the mobile application).
   - Put back the `IDN_KEYCLOAK_*` and `IDN_FIRST_ADMINISTRATOR_KEYCLOAK_USERNAME` lines, with the
     output `keycloak_url` of `70-edge`.
   - Remove the comment marks of the three blocks of Keycloak and fill them.
   - Do the same with the three blocks of `tenant-service`, with the output `alb.dns_name` of this
     layer, and add `"tenant-service"` to `alb_callers`. The same for `audit-service`.

   Check every address before applying: Keycloak creates its realm on its first start and keeps it.
4. `tenant-service` writes the state of the institution by itself, a few seconds after it starts.
   Until then every request with a token is rejected.
5. If `62-brokers` is applied (step 6), add its three services to `client_security_group_ids` there,
   then add to each one in `60-platform` `<PREFIX>_EVENTS_ENABLED = "true"` and
   `<PREFIX>_KAFKA_BOOTSTRAP_SERVERS` with the output `kafka_bootstrap_servers` (prefixes `IDN`, `TEN`
   and `AUD`) and apply again. Without it `audit-service` records nothing that the others do.

Check. Keycloak needs some minutes the first time:

```powershell
$url = terraform -chdir=..\70-edge output -raw public_url
Invoke-RestMethod "$url/auth/realms/mentora/.well-known/openid-configuration" | Select-Object issuer
curl.exe -o NUL -w "%{http_code}" "$url/auth/realms/master/.well-known/openid-configuration"
```

Expected: the issuer `<public_url>/auth/realms/mentora`, and `404` for the master realm.

A request without a token to `<public_url>/v1/institution` answers `401`, and one of the
administrator, `200`. Open `<public_url>/web/`. Loading another address of the web directly answers with status 404 and
the application, which then shows the right screen: that is how an S3 website behaves.

State: not verified.

### 12. First sign-in of the administrator

`adminmentorapredict` signs in with its user name and password. There is no second factor until
MPC-84. `identity-service` also links its account with the one of Keycloak by itself, as soon as
Keycloak answers; its log says `First administrator linked`.

Open `<public_url>/web/` and use the temporary password of step 8: it asks for a new one. The sign-in
with Keycloak has its own password, which starts equal and also has to be changed; Keycloak then
asks for the name and email of the account.

The administration console of Keycloak is not published; it is opened through the bastion. The first
time, give it the address of that tunnel, or its sign-in goes to the public address and answers 404:

```powershell
.\infra\terraform\scripts\qa-keycloak-console.ps1 -BastionInstanceId "<57: an instance id>" -AlbAddress "<60: alb.dns_name>"
```

Then open the tunnel and leave the command running:

```powershell
aws ssm start-session --target "<57: an instance id>" --document-name AWS-StartPortForwardingSessionToRemoteHost --parameters "host=<60: alb.dns_name>,portNumber=80,localPortNumber=8180"
```

Then open `http://localhost:8180/auth/admin/` with the user `admin` and the secret
`mp-qa/keycloak/console-password`. Create your own administrator there and delete `admin`.

State: not verified.

### 13. `n8n`

Detail: [`65-n8n`](../terraform/compositions/65-n8n/README.md), which lists its two secrets, its
database and how to open it. It needs steps 3 to 5 and Terraform 1.11. It is not published through
the gateway.

State: not verified.

## Pending

| What | Note |
| --- | --- |
| Domain and HTTPS | MPC-553. The web is then served from its bucket behind Cloudflare. |
| Changes of the Keycloak realm | The image imports it only the first time; later changes are made in its console. |
| Second factor of the administrator | MPC-84. Until then a password alone is enough. |
| WAF and protection of the origin | MPC-550, postponed. |
| End-to-end check | MPC-548. |

Outside this order: the data layer of [module C](../terraform/compositions/80-modulo-c/README.md)
reuses the Kafka node of [`62-brokers`](../terraform/compositions/62-brokers/README.md) and, in the
laboratory, `LabRole` for every service. Set `create_service_roles = false`, provide `existing_service_role_arn`, and use the
`kafka_bootstrap_servers` output with `kafka_replication_factor = 1`.

## Between sessions

| Check | Why |
| --- | --- |
| Load the new credentials | The old ones expired. |
| Update the three credentials of your GitHub environment before a merge into `qa` | Otherwise your laboratory is skipped. |
| Set `PERMITIR_DESPLIEGUE_AWS` to anything but `true` when you do not want images | It is your permission over your account. |
| Confirm that instances and tasks are running | The laboratory stops instances when a session ends. |
| Review the budget | Some resources charge with the session closed. |

## After a Reset, or in a new laboratory

Nothing is left: start again at step 1.

| Redo | Note |
| --- | --- |
| KMS key and state bucket | The bucket needs a new name if the old one is still taken. |
| Every `backend.hcl` and variables file | The bucket, IDs and ARNs changed. Do not reuse an old local state. |
| `terraform init` | In a directory used before: `terraform init -reconfigure '-backend-config=backend.hcl'`. |
| Image repositories and images | A rebuilt commit has another digest. |
| Secrets in Secrets Manager | Create new ones. |
| GitHub environment | New credentials and `AWS_ACCOUNT_ID`. |

## Remove what you created

Destroy the layers in reverse order, reviewing each plan:
`terraform destroy '-var-file=<variables file>'`. Destroying `62-brokers` deletes the data volumes.
The state bucket and its KMS key are not managed by Terraform in the laboratory: remove them by hand,
last, and only when no layer still needs its state.
