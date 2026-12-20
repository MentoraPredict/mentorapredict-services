variable "name" {
  description = "Name of the resources."
  type        = string
}
variable "region" { type = string }
variable "vpc_id" { type = string }
variable "cluster_arn" { type = string }
variable "subnet_ids" {
  description = "Private application subnets."
  type        = list(string)
}
variable "execution_role_arn" { type = string }
variable "grafana_password_secret_arn" {
  description = "Secret with the password of the Grafana user admin."
  type        = string
}
variable "bastion_security_group_id" { type = string }
variable "source_security_group_ids" {
  description = "Security group of each service that sends its telemetry here, by service name."
  type        = map(string)
}
variable "trace_sample_percent" {
  description = "Share of the traces without errors and not slow that is kept (DOC-A-INF-08: 5)."
  type        = number
  default     = 5
  validation {
    condition     = var.trace_sample_percent >= 0 && var.trace_sample_percent <= 100
    error_message = "Use a percentage from 0 to 100."
  }
}
variable "slow_trace_ms" {
  type    = number
  default = 1000
}
variable "cpu" {
  type    = number
  default = 1024
}
variable "memory" {
  type    = number
  default = 3072
}
variable "desired_count" {
  description = "1 runs the stack; 0 stops it."
  type        = number
  default     = 1
  validation {
    condition     = contains([0, 1], var.desired_count)
    error_message = "The stack stores its data in the task, so there is at most one."
  }
}
variable "log_retention_days" {
  type    = number
  default = 14
}
variable "images" {
  description = "Same versions as compose.observability.yml, pinned by digest."
  type = object({
    collector  = string
    prometheus = string
    tempo      = string
    loki       = string
    grafana    = string
  })
  default = {
    collector  = "otel/opentelemetry-collector-contrib:0.167.0@sha256:f563e1c93442c64c14b6922c9ec92ef611b74af509987e17014e685d64f2b8d0"
    prometheus = "prom/prometheus:v3.17.0@sha256:a6f2ddb4d32d78318cb4b13444db5bc15121785be19b74599ae1067a9a20761c"
    tempo      = "grafana/tempo:2.10.11@sha256:e9b87299373f864bcab2ec24e7c65a02569128587f7db375fd2f6d7a0cd2a745"
    loki       = "grafana/loki:3.7.11@sha256:4c86f2ad5003304c8da84d29da2279b04eb999d716f8089c88e4fa4a44b0781e"
    grafana    = "grafana/grafana:13.4.0@sha256:0dcf4655bb133fe9f477dadc16c89b28d3da234b4598221ea693c391ac0d68b2"
  }
}
