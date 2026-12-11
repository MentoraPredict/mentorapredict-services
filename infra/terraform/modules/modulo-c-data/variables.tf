variable "name_prefix" {
  description = "Resource name prefix produced by the shared tags module."
  type        = string
}
variable "vpc_id" {
  description = "VPC created by the Module A network composition."
  type        = string
}
variable "data_subnet_ids" {
  description = "Data subnet IDs created by the Module A network composition."
  type        = list(string)
  validation {
    condition     = length(var.data_subnet_ids) >= 2
    error_message = "Provide at least two data subnets in different availability zones."
  }
}
variable "postgres_client_security_group_ids" {
  description = "Existing Module A ECS/Fargate task security groups allowed to reach the Module C PostgreSQL instance."
  type        = list(string)
  default     = []
}

variable "valkey_client_security_group_ids" {
  description = "Only the existing AUL and CNT ECS/Fargate task security groups allowed to reach Valkey."
  type        = list(string)
  default     = []
}
variable "kms_deletion_window_in_days" {
  description = "Waiting period before deleting Module C KMS keys."
  type        = number
  default     = 30
}
variable "rds_instance_class" {
  description = "Instance class of the per-installation PostgreSQL instance."
  type        = string
  default     = "db.t4g.medium"
}
variable "rds_allocated_storage" {
  description = "Initial PostgreSQL storage in GiB."
  type        = number
  default     = 100
}
variable "rds_max_allocated_storage" {
  description = "Maximum PostgreSQL storage in GiB."
  type        = number
  default     = 200
}
variable "rds_backup_retention_period" {
  description = "Native RDS point-in-time recovery retention in days."
  type        = number
  default     = 7
}
variable "rds_multi_az" {
  description = "Create an RDS standby instance in a second availability zone."
  type        = bool
  default     = false
}
variable "rds_deletion_protection" {
  description = "Protect the database from accidental deletion."
  type        = bool
  default     = false
}
variable "rds_skip_final_snapshot" {
  description = "Skip the final snapshot when the database is destroyed."
  type        = bool
  default     = true
}
variable "rds_master_username" {
  description = "Master username of the shared PostgreSQL instance."
  type        = string
  default     = "mentora_admin"
}
variable "rds_ca_cert_identifier" {
  description = "RDS CA certificate used by clients with TLS."
  type        = string
  default     = "rds-ca-rsa2048-g1"
}
variable "valkey_node_type" {
  description = "ElastiCache node type for Module C Valkey."
  type        = string
  default     = "cache.t4g.micro"
}
variable "valkey_num_cache_clusters" {
  description = "Number of Valkey nodes. QA uses one; production uses a multi-AZ replica group."
  type        = number
  default     = 1
}
variable "valkey_engine_version" {
  description = "ElastiCache Valkey engine version."
  type        = string
  default     = "7.2"
}
variable "valkey_snapshot_retention_limit" {
  description = "Number of days to retain Valkey snapshots."
  type        = number
  default     = 0
}
variable "kafka_bootstrap_brokers" {
  description = "Bootstrap servers of the selected Kafka cluster. Empty does not publish the parameter."
  type        = string
  default     = ""
}
variable "ssm_prefix" {
  description = "SSM Parameter Store prefix for Module C endpoints."
  type        = string
  default     = "/mentora/staging/modulo-c"
}
variable "tags" {
  description = "Common tags produced by the shared tags module."
  type        = map(string)
}
