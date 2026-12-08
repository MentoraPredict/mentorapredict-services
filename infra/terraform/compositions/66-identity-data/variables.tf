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
variable "data_subnet_ids" { type = list(string) }
variable "client_security_group_ids" {
  type    = list(string)
  default = []
}
variable "valkey_node_type" {
  type    = string
  default = "cache.t4g.micro"
}
variable "database_instance_class" {
  type    = string
  default = "db.t4g.micro"
}
variable "bastion_security_group_id" {
  description = "Security group of the bastion of 57-connectivity, to administer the data. Null opens nothing."
  type        = string
  default     = null
}
