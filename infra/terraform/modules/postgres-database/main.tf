locals {
  name = "${var.name_prefix}-${var.name_suffix}"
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

# RDS for PostgreSQL is the database of QA; production uses Aurora, which this module does not
# create. The password of the administrator is generated and kept by RDS in Secrets Manager.
resource "aws_db_instance" "this" {
  identifier                  = local.name
  engine                      = "postgres"
  engine_version              = var.engine_version
  instance_class              = var.instance_class
  allocated_storage           = var.allocated_storage
  storage_type                = "gp3"
  storage_encrypted           = true
  db_name                     = var.database_name
  username                    = var.admin_username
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
}
