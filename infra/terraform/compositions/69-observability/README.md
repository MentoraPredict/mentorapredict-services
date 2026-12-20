# 69-observability

The monitoring stack of `compose.observability.yml` on AWS: OpenTelemetry Collector, Prometheus,
Tempo, Loki and Grafana in one Fargate task (1 vCPU, 3 GB), with a private name.

It costs while it runs, and it keeps its data in the task: a new deployment starts empty. The logs
of the services stay in CloudWatch.

## Order

1. Build and publish the images of the services from a version that carries the agent.
2. `60-platform` applied without `otel`, which gives the security group of each service.
3. Create the secret with the password of Grafana:
   `aws secretsmanager create-secret --name <env>/observability/grafana-admin --secret-string <password>`
4. This composition:

   ```bash
   cp backend.hcl.example backend.hcl && cp qa.tfvars.example qa.tfvars   # fill them in
   terraform init -backend-config=backend.hcl
   terraform plan -var-file=qa.tfvars
   terraform apply -var-file=qa.tfvars
   ```

5. `60-platform` again with `otel`, so the services start the agent (see its `qa.tfvars.example`).

Do step 5 only with images that carry the agent: without it the JVM does not start, and ECS rolls
the deployment back.

## Open Grafana

It is reachable only through the bastion of `57-connectivity`:

```bash
aws ssm start-session --target <bastion instance id> \
  --document-name AWS-StartPortForwardingSessionToRemoteHost \
  --parameters host=<output grafana_host>,portNumber=3000,localPortNumber=3000
```

Then open <http://localhost:3000> with the user `admin`.
