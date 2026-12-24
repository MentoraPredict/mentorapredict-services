variable "name_prefix" {
  description = "Resource name prefix produced by the shared tags module."
  type        = string
  validation {
    # ElastiCache limits the identifier of a replication group to 40 characters.
    condition     = length("${var.name_prefix}-idn-valkey") <= 40
    error_message = "name_prefix is too long for the identifier of the cache."
  }
}

variable "vpc_id" {
  type = string
}

variable "data_subnet_ids" {
  description = "Data subnets of the network composition, in different availability zones."
  type        = list(string)
  validation {
    condition     = length(var.data_subnet_ids) >= 2
    error_message = "Provide at least two data subnets in different availability zones."
  }
}

variable "client_security_group_ids" {
  description = "Security groups of identity-service allowed to reach the cache. Each service that reads it adds its own rule."
  type        = list(string)
  default     = []
}

variable "node_type" {
  type    = string
  default = "cache.t4g.micro"
}

variable "num_cache_clusters" {
  description = "Number of nodes. QA uses one; production uses at least two."
  type        = number
  default     = 1
}

variable "engine_version" {
  description = "ElastiCache Valkey engine version."
  type        = string
  default     = "8.0"
}
