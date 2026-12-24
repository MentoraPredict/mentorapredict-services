locals {
  name = "${var.name_prefix}-idn-valkey"
  ha   = var.num_cache_clusters > 1
}

resource "aws_elasticache_subnet_group" "this" {
  name       = local.name
  subnet_ids = var.data_subnet_ids
}

resource "aws_security_group" "this" {
  name        = local.name
  description = "Access to the authorization state that identity-service keeps in Valkey"
  vpc_id      = var.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "clients" {
  for_each = toset(var.client_security_group_ids)

  security_group_id            = aws_security_group.this.id
  referenced_security_group_id = each.value
  ip_protocol                  = "tcp"
  from_port                    = 6379
  to_port                      = 6379
}

# The authorization state contract forbids eviction: an evicted revocation would let a revoked token in.
resource "aws_elasticache_parameter_group" "this" {
  name   = local.name
  family = "valkey${split(".", var.engine_version)[0]}"

  parameter {
    name  = "maxmemory-policy"
    value = "noeviction"
  }
}

resource "random_password" "this" {
  length  = 40
  special = false
}

# No snapshots: identity-service writes the whole state again, and until then the services reject.
resource "aws_elasticache_replication_group" "this" {
  replication_group_id = local.name
  description          = "Authorization state of identity-service"

  engine               = "valkey"
  engine_version       = var.engine_version
  node_type            = var.node_type
  parameter_group_name = aws_elasticache_parameter_group.this.name

  num_cache_clusters         = var.num_cache_clusters
  automatic_failover_enabled = local.ha
  multi_az_enabled           = local.ha

  at_rest_encryption_enabled = true
  transit_encryption_enabled = true
  auth_token                 = random_password.this.result

  subnet_group_name        = aws_elasticache_subnet_group.this.name
  security_group_ids       = [aws_security_group.this.id]
  snapshot_retention_limit = 0
  maintenance_window       = "sun:05:00-sun:06:00"
}

resource "aws_secretsmanager_secret" "this" {
  name                    = local.name
  description             = "Address of the Valkey of identity-service, with its password"
  recovery_window_in_days = 7
}

resource "aws_secretsmanager_secret_version" "this" {
  secret_id = aws_secretsmanager_secret.this.id
  secret_string = jsonencode({
    url = "rediss://:${random_password.this.result}@${aws_elasticache_replication_group.this.primary_endpoint_address}:6379"
  })
}
