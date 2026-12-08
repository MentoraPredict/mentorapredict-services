# Kafka, RabbitMQ and Eureka for QA

This composition adds the platform base of MPC-535 to the `60-platform` ECS cluster, through [`modules/brokers`](../../modules/brokers):

| Component | Runs on | Data |
|---|---|---|
| Kafka (one node) | ECS, EC2 launch type, its own instance | Its own EBS volume |
| RabbitMQ (one node) | ECS, EC2 launch type, its own instance | Its own EBS volume |
| Eureka (optional) | ECS on Fargate | None; the registry lives in memory |

All three are published on one internal Network Load Balancer, separate from the ALB that receives traffic from API Gateway and CloudFront. Nothing has a public address. Only the security groups in `client_security_group_ids` can connect, and the module adds the matching egress rule to each of them.

Brokers do not use Fargate because its local disk is lost with the task. Amazon MSK and Amazon MQ are not in the Learner Lab service list.

## Requirements

- `40-network` and `60-platform` applied in the same account and region.
- The existing `LabRole` as execution role and `LabInstanceProfile` for the instances. No IAM resources are created.
- Application subnets with a route to the NAT gateway: instances pull the public images and register in ECS over HTTPS.
- For Eureka, an `eureka-server` repository in `15-shared` and its image in ECR.

## Apply

```powershell
Copy-Item backend.hcl.example backend.hcl
Copy-Item qa.tfvars.example qa.tfvars
terraform init '-backend-config=backend.hcl'
terraform plan '-var-file=qa.tfvars' -out=qa.tfplan
terraform apply qa.tfplan
```

Fill in both copies first; they are ignored by Git. The two instances (`t3.medium` by default), their volumes and the load balancer incur charges.

## Connect

| Output | Use |
|---|---|
| `kafka_bootstrap_servers` | Kafka clients, without authentication or TLS yet |
| `rabbitmq_address` | AMQP; a remote user exists only if the two secrets were set when the volume was empty |
| `eureka_url` | Eureka clients; null without Eureka |

The RabbitMQ management port is not published. Reach an instance with Session Manager, using `instance_ids`.

## Data and replacement

- A crashed or restarted container, and a stopped and started instance, keep the data.
- Replacing an instance keeps the volume: the new one mounts it without formatting. Expect an interruption of several minutes.
- If the new instance joins but its task does not start, or if deleting a service stays pending, look for the old container instance under **ECS > cluster > Infrastructure** and deregister it. ECS does not remove an instance that was stopped before it was terminated.
- `terraform destroy` deletes the data volumes.

QA does not need to keep broker data. The same mechanism is used there so it is exercised before production.

## Limitations

- One node per broker: no high availability. A lost volume or zone loses data or service. Production needs three nodes per broker in three zones, with replication; that is documented, not implemented.
- No authentication or TLS until MPC-161, MPC-162, MPC-225 and MPC-228. Do not use real data.
- The brokers use host networking, so their containers can reach the instance metadata and its role credentials.
- The Learner Lab stops instances when a session ends.
- Module C now uses this Kafka node through `kafka_bootstrap_servers` (plaintext, NLB port 9092) and can reuse `LabRole` instead of creating one IAM role per service (MPC-407).

## Verification

`terraform test` in `modules/brokers` runs with a mocked provider. It does not prove an AWS deployment. The container settings of both brokers were also run locally with Docker: each became healthy and a second container on the same volume kept the data. RabbitMQ runs as its own user because a health check run as root during the first start left its cookie unreadable. A separate throwaway test in the Learner Lab on 2026-12-03 showed that an instance with `LabInstanceProfile` joins ECS and that Kafka data on EBS survives replacing the instance; it did not cover this module, RabbitMQ, the load balancer or Eureka.
