# QA: first start of a laboratory

How to bring up QA in an empty AWS Academy Learner Lab, in order. Each step says what to run, how to
check it and where the detail of the layer is. It covers what can be deployed today;
`identity-service` and the API Gateway are [pending](#pending-steps).

**Verification state:** this guide has not yet been followed from start to end in an empty
laboratory. Treat every command as unverified until someone runs it, then record the result in the
"State" line of the step. What was tried before, on its own, is noted in the same line.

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
| [6](#6-kafka-rabbitmq-and-eureka) | Kafka, RabbitMQ and Eureka | Written, never applied as a whole |
| [Pending](#pending-steps) | Data of `identity-service`, `identity-service` and the API Gateway | Cannot be completed yet |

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
  "eureka-server"    = { consumer_account_ids = [] }
  "identity-service" = { consumer_account_ids = [] }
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
overwritten.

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

## Pending steps

| Step | Layer | What is missing |
| --- | --- | --- |
| Valkey of `identity-service` | [`66-identity-data`](../terraform/compositions/66-identity-data/README.md) | The security group of the `identity-service` tasks, which do not exist yet (MPC-662). |
| Database, keys, deployment, emergency administrator and test data of `identity-service` | `60-platform` and new scripts | MPC-662, which adds its steps to this guide. |
| API Gateway and authorizer | [`70-edge`](../terraform/compositions/70-edge/README.md) | The Valkey above, an internal ALB with a service, a domain and certificate for HTTPS (MPC-553), the secret and role of the authorizer. Origin protection is postponed (MPC-550). |
| End-to-end check | | MPC-548. |

Optional and outside this order: [`n8n`](../terraform/compositions/65-n8n/README.md). The data layer
of [module C](../terraform/compositions/80-modulo-c/README.md) reuses the Kafka node of
[`62-brokers`](../terraform/compositions/62-brokers/README.md) and, in the laboratory, `LabRole` for
every service. Set `create_service_roles = false`, provide `existing_service_role_arn`, and use the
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
