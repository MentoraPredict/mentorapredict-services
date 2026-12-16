# n8n on ECS/Fargate

One private n8n task with its own PostgreSQL 17 database on RDS (MPC-376). It is separate from
the `ecs` module because it needs secrets, a database and a deployment that never runs two tasks.
Use it through [`compositions/65-n8n`](../../compositions/65-n8n/README.md).

## What it creates

- An ECS service on Fargate in the private application subnets, without a public IP. The cluster
  already exists.
- An RDS PostgreSQL instance in the data subnets: encrypted, not public, single zone. n8n connects
  over TLS and verifies the certificate.
- Security groups. The editor accepts connections only from the SSM bastion. The task can only
  open connections to PostgreSQL, to port 443 and, with `broker_security_group_id`, to RabbitMQ
  (port 5672) on the load balancer of the brokers.
- A CloudWatch log group.

It adds one outbound rule to the bastion security group and, with `broker_security_group_id`, one
inbound rule to the security group of the brokers. It creates no IAM role, secret value,
cluster or load balancer, and no workflow or workflow credential.

## Secrets

The database password uses an ephemeral resource and a write-only argument, so Terraform does not
store it in the plan or the state. ECS receives the encryption key and the password from Secrets
Manager when the task starts: after changing one, force a new deployment. After changing the
database password, also increase `db_password_version`.

## Limits

- Outbound HTTPS is open to any address: there is no egress proxy.
- No access to Kafka: the flows use RabbitMQ, which carries tasks, and Kafka carries events.
- No access to port 465, so the email flow cannot send from AWS yet (MPC-738).
- Workflows cannot read environment variables.
- One task and one database zone: a deployment or a zone failure stops n8n.

## Tests

```powershell
terraform init -backend=false
terraform test
```

The tests use a mock provider and create nothing in AWS.
