# ECS/Fargate for QA

This composition creates an ECS cluster and the Fargate services supplied in `services`. Obtain the VPC ID and private `aplicacion` subnet IDs from `40-network`. Configure a separate S3 backend key for this composition.

An empty `services` map leaves the cluster without application services. Removing a service from this map removes its Terraform-managed ECS service, task definition, log group and security group; review the plan before applying, especially if logs must be retained.

Supply an existing ECS task execution role ARN with a trust policy for `ecs-tasks.amazonaws.com` and permissions to pull ECR images and write CloudWatch logs. The identity running Terraform also needs permission to pass that role to ECS. If a service itself needs AWS permissions, supply a separate `task_role_arn` for it. Learner Lab may restrict these roles and permissions; validate them before applying.

Provide immutable image tags or image digests. `environment` takes non-secret values only. Do not put passwords, tokens or other secrets in Terraform variables, task definitions or the repository: pass them by reference in `secrets`, as described in [Secrets](#secrets). Private tasks require working outbound connectivity to ECR and CloudWatch Logs through the existing NAT or suitable endpoints. The application subnets and their routes must be verified before deployment.

Each ECS service has its own security group. No service-to-service ingress is enabled by default; `service_connections` explicitly allows a source, destination and TCP port. Outbound HTTPS is enabled for each service for AWS endpoints; tighter destination restrictions, database and other application-specific access must be configured separately. Service discovery with Eureka and gRPC integration are pending in MPC-300; transport encryption and service-to-service authorization require a separate design and validation.

The configuration is not proof of an AWS deployment. Run `terraform fmt`, `terraform validate`, module tests and `terraform plan`, then verify an image pull and CloudWatch logs in an authorized environment. Do not use a production image or real credentials in example files.

Learner Lab denied `servicediscovery:CreateHttpNamespace` during the initial Service Connect experiment. Service discovery was subsequently moved to Eureka (MPC-300); it is not implemented by this composition.

## Secrets

`secrets` maps an environment variable to the ARN of a Secrets Manager secret or of an SSM parameter. ECS reads the value when the task starts, so Terraform and the task definition only keep the reference. Create the secret outside Terraform.

```hcl
services = {
  service_name = {
    image = "<account>.dkr.ecr.<region>.amazonaws.com/<repository>@sha256:<digest>"
    port  = 8080
    secrets = {
      DB_PASSWORD = "arn:aws:secretsmanager:<region>:<account>:secret:<name>"
    }
  }
}
```

The task execution role needs `secretsmanager:GetSecretValue` or `ssm:GetParameters` for those references (and `kms:Decrypt` with a customer key). Whether the Learner Lab role allows it has not been verified. A secret mounted as a file, such as a signing key, is not covered yet.

## Optional internal ALB

The `alb` input defaults to null. Set it to create an internal application load balancer, IP target groups, listener rules and security group rules from the ALB to the routed ECS tasks. ECS registers each task IP in its target group. Listener paths are forwarded unchanged; configure paths and application routes accordingly.

```hcl
alb = {
  listener_port = 80
  allowed_source_security_groups = {
    vpc_link = "sg-REPLACE_WITH_VPC_LINK_SECURITY_GROUP"
  }
  routes = {
    service_name = {
      path_patterns     = ["/replace-with-service-route/*"]
      priority          = 10
      health_check_path = "/actuator/health/readiness"
    }
  }
}
```

`health_check_path` defaults to `/actuator/health/readiness`, which the Java services answer without a token; the load balancer accepts only statuses 200 to 399. Set another path for a service that does not offer it. On an environment applied with the former default (`/`), the first plan changes the target group: review and apply it before using the image deployment below, which only accepts changes to one image.

Route names must match keys in `services`. Without an explicit source security group, the ALB has no inbound rule; target health checks can still run. Use a trusted source security group for the lab, and later the VPC Link and CloudFront VPC origin security groups when those integrations exist. CloudFront manages its VPC origin security group; do not create or modify it. API Gateway and CloudFront integration are not deployed here.

When upgrading from the original shared task security group, the plan replaces it with one group per service and updates the ECS service network configuration. This can restart tasks and removes the old shared-group rules. Review the exact plan and dependencies before applying; do not remove groups manually from AWS.

The example uses HTTP only for a private lab test. For HTTPS, supply an ACM `certificate_arn` and the desired listener port. The target group currently uses HTTP to the ECS container; end-to-end encryption and the final TLS configuration require separate validation. Enabling or changing load balancing updates the ECS service and triggers a deployment. Review the plan and validate target health and actual traffic before declaring MPC-539 complete. The deployed ALB incurs AWS charges.

`alb_callers` lets a service call the ALB itself, as `identity-service` does to reach Keycloak, and `bastion_security_group_id` lets the bastion reach it, which is the only way to the Keycloak console. `health_check_grace_seconds` of a service gives its tasks time to start before the health checks count.

## Manual QA deployment (MPC-541)

Run these steps on your own machine; this procedure does not trigger GitHub Actions. Select one lab account and use its temporary AWS credentials, existing `60-platform` backend and complete Terraform variables. The account must already contain the platform, ECS service, ALB route and an ECR image identified by digest. Use the same account and region for all commands. Do not commit credentials, backend files, variable files, state or plans.

From this directory, initialize Terraform with your existing local backend configuration, then verify the account and repository. Replace the placeholders with your own non-secret values:

```powershell
aws sts get-caller-identity
terraform init '-backend-config=backend.hcl'
aws ecr describe-images --region <region> --repository-name <repository> --image-ids imageDigest=sha256:<digest>
```

In your local variables file, set the existing service's `image` to `<account>.dkr.ecr.<region>.amazonaws.com/<repository>@sha256:<digest>`. Keep all other service images and configuration aligned with the current state. Create and review a plan:

```powershell
terraform plan '-var-file=qa.tfvars' -out=qa.tfplan
terraform show -no-color qa.tfplan
```

Check that the plan changes only the intended service image and resulting task revision. Stop and investigate any unrelated change; do not apply the plan until it is understood. When the reviewed plan is correct, apply that exact plan:

```powershell
terraform apply qa.tfplan
aws ecs wait services-stable --region <region> --cluster <cluster> --services <service>
aws ecs describe-services --region <region> --cluster <cluster> --services <service>
aws elbv2 describe-target-health --region <region> --target-group-arn <target-group-arn>
```

Verify that the requested task definition is active, its running and desired counts agree, and the target group reports healthy targets. Inspect the task definition to confirm its image digest. The commands succeeding alone do not prove that a rollback did not occur. Record the previous digest before deployment; to restore it, update the local variables file, create and review a new plan, apply it and repeat the checks. ECS can automatically roll back a failed rolling deployment only when an earlier completed deployment exists.

The local plan and state may contain sensitive information: protect them and remove temporary plan files after use. Checking that an image exists does not prove its provenance or replace scanning. The commands and real rollback still require validation in an authorized AWS account with non-production data.

The GitHub Actions workflow and automatic deployment are deferred to MPC-551.
