variable "name" {
  description = "Prefix of the resource names."
  type        = string
}

variable "region" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "subnet_ids" {
  description = "Private application subnets with outbound access, in different zones."
  type        = list(string)
  validation {
    condition     = length(var.subnet_ids) >= 2 && length(distinct(var.subnet_ids)) == length(var.subnet_ids)
    error_message = "Provide at least two distinct private subnets."
  }
}

variable "cluster_arn" {
  description = "Existing ECS cluster, shared with the application services."
  type        = string
  validation {
    condition     = can(regex("^arn:[^:]+:ecs:[a-z0-9-]+:[0-9]{12}:cluster/.+", var.cluster_arn))
    error_message = "Provide the ARN of an existing ECS cluster."
  }
}

variable "execution_role_arn" {
  description = "Existing ECS task execution role. In the Learner Lab, LabRole."
  type        = string
  validation {
    condition     = can(regex("^arn:[^:]+:iam::[0-9]{12}:role/.+", var.execution_role_arn))
    error_message = "Provide the ARN of an existing IAM role."
  }
}

variable "instance_profile_name" {
  description = "Existing instance profile that lets an EC2 instance join ECS and accept Session Manager."
  type        = string
  default     = "LabInstanceProfile"
}

variable "client_security_group_ids" {
  description = "Security groups of the services allowed to connect, keyed by service name."
  type        = map(string)
  default     = {}
}

variable "kafka" {
  description = "Single Kafka node on its own EC2 instance and data volume."
  type = object({
    image            = optional(string, "apache/kafka:4.0.0@sha256:3f7b939115cd4872e9cee9369d80bd69712fde55f9902f46d793f64848dedc75")
    instance_type    = optional(string, "t3.medium")
    memory           = optional(number, 3072)
    data_volume_size = optional(number, 20)
  })
  default = {}
  validation {
    condition     = can(regex("^.+(:[^/:]+|@sha256:[a-f0-9]{64})$", var.kafka.image)) && !endswith(lower(var.kafka.image), ":latest")
    error_message = "The Kafka image must have an explicit version."
  }
}

variable "rabbitmq" {
  description = "Single RabbitMQ node. The secrets create the first user on an empty volume; without them only the local guest user exists."
  type = object({
    image               = optional(string, "rabbitmq:4.4.1-management-alpine@sha256:e5912b7339fb6562df504f7c3f82da41848890eb587f349980a3576a57c79f44")
    instance_type       = optional(string, "t3.medium")
    memory              = optional(number, 3072)
    data_volume_size    = optional(number, 20)
    user_secret_arn     = optional(string)
    password_secret_arn = optional(string)
  })
  default = {}
  validation {
    condition     = can(regex("^.+(:[^/:]+|@sha256:[a-f0-9]{64})$", var.rabbitmq.image)) && !endswith(lower(var.rabbitmq.image), ":latest")
    error_message = "The RabbitMQ image must have an explicit version."
  }
  validation {
    condition = (var.rabbitmq.user_secret_arn == null) == (var.rabbitmq.password_secret_arn == null) && alltrue([
      for reference in compact([var.rabbitmq.user_secret_arn, var.rabbitmq.password_secret_arn]) :
      can(regex("^arn:aws[a-z-]*:(secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:|ssm:[a-z0-9-]+:[0-9]{12}:parameter/).+", reference))
    ])
    error_message = "Set both secrets or neither, as ARNs of Secrets Manager secrets or SSM parameters."
  }
}

variable "eureka" {
  description = "Eureka server on Fargate, published on the same load balancer; null does not create it."
  type = object({
    image  = string
    cpu    = optional(number, 512)
    memory = optional(number, 1024)
  })
  default = null
  validation {
    condition     = var.eureka == null ? true : can(regex("^.+(:[^/:]+|@sha256:[a-f0-9]{64})$", var.eureka.image)) && !endswith(lower(var.eureka.image), ":latest")
    error_message = "The Eureka image must have an explicit version."
  }
}

variable "log_retention_days" {
  type    = number
  default = 30
}
