variable "region" {
  type = string
  validation {
    condition     = contains(["us-east-1", "us-west-2"], var.region)
    error_message = "Use an approved region."
  }
}
variable "owner" { type = string }
variable "cost_center" { type = string }
variable "confidentiality" { type = string }
variable "infrastructure_version" { type = string }
variable "vpc_id" { type = string }
variable "subnet_ids" { type = list(string) }
variable "alb_arn" { type = string }
variable "alb_security_group_id" { type = string }
variable "backend_uri" { type = string }
variable "backend_port" { type = number }
variable "authorizer_lambda_arn" { type = string }
variable "enable_default_endpoint" {
  type    = bool
  default = false
}
variable "allowed_origin" { type = string }
variable "usage_plans" {
  type = map(object({
    rate_limit   = number
    burst_limit  = number
    quota_limit  = optional(number)
    quota_period = optional(string, "MONTH")
  }))
  default = {}
}
variable "api_key_plan_bindings" {
  type = map(object({
    api_key_id = string
    plan       = string
  }))
  default = {}
}
variable "stage_name" {
  type    = string
  default = "qa"
}
