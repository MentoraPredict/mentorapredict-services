mock_provider "aws" {}

variables {
  name                        = "mp-staging-obs"
  region                      = "us-east-1"
  vpc_id                      = "vpc-0123456789abcdef0"
  cluster_arn                 = "arn:aws:ecs:us-east-1:123456789012:cluster/mp-staging-ecs"
  subnet_ids                  = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
  execution_role_arn          = "arn:aws:iam::123456789012:role/ecs-execution"
  grafana_password_secret_arn = "arn:aws:secretsmanager:us-east-1:123456789012:secret:grafana-AbCdEf"
  bastion_security_group_id   = "sg-0123456789abcdef1"
  source_security_group_ids   = { identity-service = "sg-0123456789abcdef2" }
}

run "private_stack" {
  command = plan

  assert {
    condition     = aws_ecs_service.this.launch_type == "FARGATE" && aws_ecs_service.this.network_configuration[0].assign_public_ip == false
    error_message = "The stack must run on Fargate without a public address."
  }
  assert {
    condition     = aws_vpc_security_group_ingress_rule.grafana.referenced_security_group_id == var.bastion_security_group_id && aws_vpc_security_group_ingress_rule.grafana.cidr_ipv4 == null
    error_message = "Only the bastion may reach Grafana."
  }
  assert {
    condition     = alltrue([for rule in aws_vpc_security_group_ingress_rule.otlp : rule.cidr_ipv4 == null && rule.from_port == 4318])
    error_message = "Only the listed services may send telemetry."
  }
  assert {
    condition     = strcontains(local.files["otel-collector.yml"], "localhost:4319") && !strcontains(local.files["otel-collector.yml"], "tempo:4317") && strcontains(local.files["tempo.yml"], "127.0.0.1:4319")
    error_message = "The collector must send the traces to the port of Tempo in the same task."
  }
  assert {
    condition     = !strcontains(local.files["prometheus.yml"], "otel-collector:") && !strcontains(local.files["grafana/provisioning/datasources/datasources.yml"], "http://prometheus:")
    error_message = "No file may name a container of compose."
  }
  assert {
    condition     = contains(keys(local.files), "grafana/dashboards/modulo-a/golden-signals.json")
    error_message = "The dashboards of gitops must travel with the task."
  }
}
