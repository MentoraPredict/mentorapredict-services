# ECS/Fargate for QA

This composition creates an ECS cluster and the Fargate services supplied in `services`. Obtain the VPC ID and private `aplicacion` subnet IDs from `40-network`. Configure a separate S3 backend key for this composition.

Supply an existing ECS task execution role ARN with a trust policy for `ecs-tasks.amazonaws.com` and permissions to pull ECR images and write CloudWatch logs. The identity running Terraform also needs permission to pass that role to ECS. If a service itself needs AWS permissions, supply a separate `task_role_arn` for it. Learner Lab may restrict these roles and permissions; validate them before applying.

Provide immutable image tags or image digests and non-secret environment values only. Do not put passwords, tokens or other secrets in Terraform variables, task definitions or the repository. Private tasks require working outbound connectivity to ECR and CloudWatch Logs through the existing NAT or suitable endpoints. The application subnets and their routes must be verified before deployment.

The tasks' security group permits the configured service ports between tasks and outbound HTTPS. Database and other application-specific network access must be configured separately. The ALB, its target groups and its ingress rule are part of MPC-539; API Gateway is part of MPC-540. Service discovery with Eureka and gRPC integration are pending in MPC-300; transport encryption and service-to-service authorization require a separate design and validation.

The configuration is not proof of an AWS deployment. Run `terraform fmt`, `terraform validate`, module tests and `terraform plan`, then verify an image pull and CloudWatch logs in an authorized environment. Do not use a production image or real credentials in example files.

Learner Lab denied `servicediscovery:CreateHttpNamespace` during the initial Service Connect experiment. Service discovery was subsequently moved to Eureka (MPC-300); it is not implemented by this composition.
