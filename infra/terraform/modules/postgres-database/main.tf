locals {
  name   = "${var.name_prefix}-${var.name_suffix}"
  aurora = var.engine == "aurora"
}

resource "aws_db_subnet_group" "this" {
  name       = local.name
  subnet_ids = var.data_subnet_ids
}

# Without rules of its own: whoever deploys a client opens the port for it.
resource "aws_security_group" "this" {
  name        = local.name
  description = "Access to the PostgreSQL database ${var.database_name}"
  vpc_id      = var.vpc_id
}

# RDS for PostgreSQL is the database of QA, in one zone and disposable. The password of the
# administrator is generated and kept by RDS in Secrets Manager.
resource "aws_db_instance" "this" {
  count             = local.aurora ? 0 : 1
  identifier        = local.name
  engine            = "postgres"
  engine_version    = var.engine_version
  instance_class    = coalesce(var.instance_class, "db.t4g.micro")
  allocated_storage = var.allocated_storage
  storage_type      = "gp3"
  storage_encrypted = true
  # A restored database keeps the name and the administrator of its backup.
  db_name                     = var.snapshot_identifier == null ? var.database_name : null
  username                    = var.snapshot_identifier == null ? var.admin_username : null
  snapshot_identifier         = var.snapshot_identifier
  manage_master_user_password = true
  db_subnet_group_name        = aws_db_subnet_group.this.name
  vpc_security_group_ids      = [aws_security_group.this.id]
  publicly_accessible         = false
  multi_az                    = false
  backup_retention_period     = var.backup_retention_days
  apply_immediately           = true
  # A laboratory is disposable and holds fictitious data only.
  skip_final_snapshot = true
  deletion_protection = false

  # Changing it would replace the database.
  lifecycle {
    ignore_changes = [snapshot_identifier]
  }
}

# Aurora is the database of production: its instances are spread over the zones, one of them takes
# over when the writer fails, and the data cannot be destroyed by mistake.
resource "aws_rds_cluster" "this" {
  count                       = local.aurora ? 1 : 0
  cluster_identifier          = local.name
  engine                      = "aurora-postgresql"
  engine_version              = var.aurora_engine_version
  database_name               = var.snapshot_identifier == null ? var.database_name : null
  master_username             = var.snapshot_identifier == null ? var.admin_username : null
  snapshot_identifier         = var.snapshot_identifier
  manage_master_user_password = true
  db_subnet_group_name        = aws_db_subnet_group.this.name
  vpc_security_group_ids      = [aws_security_group.this.id]
  storage_encrypted           = true
  backup_retention_period     = max(var.backup_retention_days, 7)
  deletion_protection         = true
  skip_final_snapshot         = false
  final_snapshot_identifier   = "${local.name}-final"

  lifecycle {
    ignore_changes = [snapshot_identifier]
  }
}

resource "aws_rds_cluster_instance" "this" {
  count               = local.aurora ? var.aurora_instances : 0
  identifier          = "${local.name}-${count.index}"
  cluster_identifier  = aws_rds_cluster.this[0].id
  engine              = aws_rds_cluster.this[0].engine
  engine_version      = aws_rds_cluster.this[0].engine_version
  instance_class      = coalesce(var.instance_class, "db.t4g.medium")
  publicly_accessible = false
}
