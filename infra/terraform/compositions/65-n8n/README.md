# n8n

Starts n8n on ECS/Fargate with the [`n8n` module](../../modules/n8n/README.md), on top of the
existing staging infrastructure. This code has not been applied to AWS.

## Order

| Composition | What n8n takes from it | Variable here |
| --- | --- | --- |
| `00-bootstrap` | State bucket and KMS key | `backend.hcl` |
| `40-network` | `vpc_id`; `subnet_ids_by_tier`: `aplicacion` and `datos` | `vpc_id`, `application_subnet_ids`, `data_subnet_ids` |
| `57-connectivity` | `security_group_id` and `instance_ids` of the bastion | `bastion_security_group_id`; the tunnel |
| `60-platform` | `cluster_name`. An empty `services` map is enough | `cluster_name` |
| `62-brokers` | `nlb_security_group_id`, to reach RabbitMQ. Leave it out while there are no brokers | `broker_security_group_id` |
| `65-n8n` | n8n and its database | |

The values are copied into `qa.tfvars` by hand, as in the other platform compositions. Read them
with `terraform output` in each directory.

## Before the plan

1. The compositions above are applied in the same account and region, including the NAT gateway:
   the task pulls its image from Docker Hub through it.
2. An existing execution role, such as the one of `60-platform`, can write logs and call
   `secretsmanager:GetSecretValue` on both secrets (plus `kms:Decrypt` if they use a customer
   managed key). In the Learner Lab, check whether `LabRole` does; this is not verified.
3. The identity that runs Terraform can read both secrets and create RDS, ECS, security group and
   CloudWatch resources, and pass that role to ECS.
4. Two plain text secrets exist. Create each one from a temporary file outside the repository, so
   the value does not stay in the shell history, and delete the file afterwards. Save the files
   without a final line break.

   ```powershell
   aws secretsmanager create-secret --region us-east-1 --name <name> --secret-string file://<path>
   ```

   | `secret_arns` key | Value |
   | --- | --- |
   | `encryption_key` | Long random string. Losing or changing it makes the stored credentials unreadable. |
   | `db_password` | At least 8 printable characters, without `/`, `"`, `@` or spaces. |

5. Download the RDS CA bundle of the region from
   `https://truststore.pki.rds.amazonaws.com/us-east-1/us-east-1-bundle.pem`.

## Plan and apply

Terraform 1.11 or newer.

```powershell
Copy-Item qa.tfvars.example qa.tfvars
Copy-Item backend.hcl.example backend.hcl
terraform init '-backend-config=backend.hcl'
terraform plan '-var-file=qa.tfvars' -out=qa.tfplan
terraform show -no-color qa.tfplan
```

Apply that plan only after reviewing it and the cost (RDS, Fargate and the existing NAT gateway):

```powershell
terraform apply qa.tfplan
$cluster = '<cluster_name>'
$service = terraform output -raw service_name
aws ecs wait services-stable --region us-east-1 --cluster $cluster --services $service
```

If the service does not become stable, read the ECS service events and the log group of the
`log_group_name` output.

## Open the editor

The editor has no public address. Open a tunnel through the bastion to the private IP of the task,
which changes on every deployment. It needs the Session Manager plugin of the AWS CLI.

```powershell
$task = aws ecs list-tasks --region us-east-1 --cluster $cluster --service-name $service --query 'taskArns[0]' --output text
$ip = aws ecs describe-tasks --region us-east-1 --cluster $cluster --tasks $task --query "tasks[0].attachments[0].details[?name=='privateIPv4Address'].value | [0]" --output text
aws ssm start-session --region us-east-1 --target <bastion-instance-id> --document-name AWS-StartPortForwardingSessionToRemoteHost --parameters "host=$ip,portNumber=5678,localPortNumber=5679"
```

Open `http://localhost:5679` and create the owner account at once, with a new password.

## Stop it

Set `desired_count = 0`, then plan and apply. The database keeps running and keeps its cost. It has
deletion protection: removing it means first setting `db_deletion_protection` to `false` in the
module call.
