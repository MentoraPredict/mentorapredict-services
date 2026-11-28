# ECS/Fargate for QA

This composition creates an ECS cluster and the Fargate services supplied in `services`. Obtain the VPC ID and private `aplicacion` subnet IDs from `40-network`. Configure a separate S3 backend key for this composition.

An empty `services` map leaves the cluster without application services. Removing a service from this map removes its Terraform-managed ECS service, task definition, log group and security group; review the plan before applying, especially if logs must be retained.

Supply an existing ECS task execution role ARN with a trust policy for `ecs-tasks.amazonaws.com` and permissions to pull ECR images and write CloudWatch logs. The identity running Terraform also needs permission to pass that role to ECS. If a service itself needs AWS permissions, supply a separate `task_role_arn` for it. Learner Lab may restrict these roles and permissions; validate them before applying.

Provide immutable image tags or image digests and non-secret environment values only. Do not put passwords, tokens or other secrets in Terraform variables, task definitions or the repository. Private tasks require working outbound connectivity to ECR and CloudWatch Logs through the existing NAT or suitable endpoints. The application subnets and their routes must be verified before deployment.

Each ECS service has its own security group. No service-to-service ingress is enabled by default; `service_connections` explicitly allows a source, destination and TCP port. Outbound HTTPS is enabled for each service for AWS endpoints; tighter destination restrictions, database and other application-specific access must be configured separately. Service discovery with Eureka and gRPC integration are pending in MPC-300; transport encryption and service-to-service authorization require a separate design and validation.

The configuration is not proof of an AWS deployment. Run `terraform fmt`, `terraform validate`, module tests and `terraform plan`, then verify an image pull and CloudWatch logs in an authorized environment. Do not use a production image or real credentials in example files.

Learner Lab denied `servicediscovery:CreateHttpNamespace` during the initial Service Connect experiment. Service discovery was subsequently moved to Eureka (MPC-300); it is not implemented by this composition.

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
      health_check_path = "/"
    }
  }
}
```

Route names must match keys in `services`. Without an explicit source security group, the ALB has no inbound rule; target health checks can still run. Use a trusted source security group for the lab, and later the VPC Link and CloudFront VPC origin security groups when those integrations exist. CloudFront manages its VPC origin security group; do not create or modify it. API Gateway and CloudFront integration are not deployed here.

When upgrading from the original shared task security group, the plan replaces it with one group per service and updates the ECS service network configuration. This can restart tasks and removes the old shared-group rules. Review the exact plan and dependencies before applying; do not remove groups manually from AWS.

The example uses HTTP only for a private lab test. For HTTPS, supply an ACM `certificate_arn` and the desired listener port. The target group currently uses HTTP to the ECS container; end-to-end encryption and the final TLS configuration require separate validation. Enabling or changing load balancing updates the ECS service and triggers a deployment. Review the plan and validate target health and actual traffic before declaring MPC-539 complete. The deployed ALB incurs AWS charges.

## QA deployment workflow (MPC-541)

`.github/workflows/deploy-ecs-qa.yml` is reusable by the future build-and-publish workflow (MPC-154) and can also be started manually from the `qa` branch. It does not build or publish images. The caller supplies an existing service name and a private ECR image URI pinned by digest; the image must exist in the QA account and region. Merges will trigger deployment only once MPC-154 invokes this workflow with the published digest.

Before using it, provision the platform, service and ALB separately and configure a GitHub Actions environment named `qa` restricted to the `qa` branch. Set its variables `QA_AWS_ACCOUNT_ID` and `QA_AWS_REGION`, and its secrets `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `AWS_SESSION_TOKEN`, `QA_PLATFORM_BACKEND_HCL` and `QA_PLATFORM_TFVARS_JSON`. The backend configuration must point to the existing `60-platform` state and must not contain AWS credentials; the JSON contains the complete non-secret Terraform variables for that environment and all existing services and ALB routes. Keep application credentials in the appropriate secrets-management solution, not in Terraform environment values. Renew all three temporary AWS credential secrets whenever the lab credentials expire.

The workflow reads the existing state and preserves other services' currently deployed images. It validates that the image digest exists in ECR and rejects a plan that changes resources or service settings outside the chosen image deployment. Checking that an image exists does not establish its provenance or replace the scan and signature checks in MPC-154. Infrastructure changes, new services, connection rules and new target groups must be applied separately. Plan and state JSON are treated as sensitive temporary files; they are never printed or uploaded and are deleted at the end of the job.

The ECS deployment circuit breaker requests rollback on a failed rolling deployment when a previous completed deployment exists. The workflow waits for ECS, checks that the requested Terraform task revision is actually active and verifies target health; a rollback to the previous revision therefore fails the workflow rather than reporting success. To restore an earlier version deliberately, run the workflow on `qa` with the previous image digest and verify the result. If ECS has rolled back but Terraform still records the failed revision, this invocation also reconciles the desired image in Terraform. The first deployment has no previous revision available for automatic rollback.

The workflow and the real deployment have not yet been exercised in GitHub Actions or AWS. Completion requires MPC-154 to publish an image and call this workflow, the necessary GitHub environment configuration and temporary AWS permissions, and a real QA service with an attached target group. Validate success, failed deployment and rollback with non-production data before considering MPC-541 complete.
