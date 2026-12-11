variable "name_prefix" {
  description = "Resource name prefix produced by the shared tags module."
  type        = string
}

variable "environment" {
  description = "Environment of the resources."
  type        = string
}

variable "region" {
  description = "AWS region of the Module A QA infrastructure."
  type        = string
}

variable "account_id" {
  description = "AWS account that owns the Module C resources."
  type        = string
}

variable "service" {
  description = "Three-letter Module C service code."
  type        = string
  validation {
    condition     = can(regex("^[A-Z]{3}$", var.service))
    error_message = "service must be a three-letter uppercase code."
  }
}

variable "service_name" {
  description = "ECS service name associated with this task role."
  type        = string
}

variable "level" {
  description = "Service level: 1 or 2."
  type        = number
  validation {
    condition     = contains([1, 2], var.level)
    error_message = "level must be 1 or 2."
  }
}

variable "database_name" {
  description = "PostgreSQL database owned by the service."
  type        = string
}

variable "topics" {
  description = "Combined topic list retained for existing consumers of the parameter."
  type        = list(string)
}

variable "produced_topics" {
  description = "Exact Module C topics this service is allowed to produce."
  type        = list(string)
  default     = []
}

variable "consumed_topics" {
  description = "Exact Module C and approved external topics this service is allowed to consume directly."
  type        = list(string)
  default     = []
}

variable "lake_ingestion_topics" {
  description = "Restricted topics this service may receive only through the approved analytics lake-ingestion path."
  type        = list(string)
  default     = []
}

variable "valkey_enabled" {
  description = "Whether the service uses the Valkey cache."
  type        = bool
}

variable "role_name_prefix" {
  description = "Prefix of the ECS task role and database secret names."
  type        = string
  default     = "mentora-qa"
}

variable "db_host" {
  description = "PostgreSQL writer endpoint."
  type        = string
}

variable "db_port" {
  description = "PostgreSQL port."
  type        = number
}

variable "db_sslmode" {
  description = "PostgreSQL SSL mode used by the service."
  type        = string
  default     = "require"
}

variable "valkey_endpoint" {
  description = "Valkey primary endpoint when the service uses the cache."
  type        = string
  default     = ""
}

variable "valkey_port" {
  description = "Valkey TLS port."
  type        = number
  default     = 6379
}

variable "valkey_secret_arn" {
  description = "ARN of the Valkey auth token secret when the service uses the cache."
  type        = string
  default     = ""
}

variable "kafka_bootstrap_brokers" {
  description = "Bootstrap servers of the QA Kafka node (plaintext, NLB port 9092). Empty does not publish the parameter."
  type        = string
  default     = ""
}

variable "kafka_cluster_arn" {
  description = "Approved MSK cluster ARN. Empty in QA, where the shared broker is plaintext and does not use IAM authentication."
  type        = string
  default     = ""
}

variable "kafka_consumer_group_prefix" {
  description = "Exact consumer-group prefix owned by the service. Empty disables the consumer-group statement."
  type        = string
  default     = ""
}

variable "additional_kafka_read_topics" {
  description = "Upstream Module A/B topics consumed by this service beyond the canonical Module C contract."
  type        = list(string)
  default     = []
}

variable "additional_policy_json" {
  description = "Optional documented exception merged into the least-privilege policy, for example a temporary S3 grant."
  type        = string
  default     = null
  nullable    = true
}

variable "create_iam_role" {
  description = "Create one ECS task role and policy for the service. Set false to reuse an existing role, as the Learner Lab requires."
  type        = bool
  default     = true
}

variable "existing_role_arn" {
  description = "Existing IAM role reused by the Fargate task when create_iam_role is false, for example LabRole."
  type        = string
  default     = null
  nullable    = true
}

variable "s3_bucket_arns" {
  description = "S3 buckets the service may read or write."
  type        = list(string)
  default     = []
}

variable "s3_kms_key_arns" {
  description = "KMS keys used by the S3 buckets."
  type        = list(string)
  default     = []
}

variable "data_kms_key_arn" {
  description = "ARN of the KMS key shared by PostgreSQL and Valkey."
  type        = string
}

variable "kms_deletion_window_in_days" {
  description = "Waiting period before deleting the service KMS key."
  type        = number
  default     = 30
}

variable "rotation_lambda_arn" {
  description = "Optional Secrets Manager rotation Lambda provided by the platform."
  type        = string
  default     = null
  nullable    = true
}

variable "ssm_prefix" {
  description = "SSM Parameter Store prefix for Module C endpoints."
  type        = string
}

variable "tags" {
  description = "Common tags produced by the shared tags module."
  type        = map(string)
}
