# ---------------------------------------------------------------------------
# Database
#
# RDS Postgres with the PostGIS extension created by Flyway's V1 migration
# (the master user carries rds_superuser, which is enough to CREATE EXTENSION).
#
# manage_master_user_password hands password generation and storage to RDS,
# which keeps it in Secrets Manager and out of Terraform state entirely. Nothing
# in this repo ever sees the value; the task definition references the secret ARN.
# ---------------------------------------------------------------------------

resource "aws_db_parameter_group" "this" {
  name_prefix = "${local.name}-"
  family      = var.db_parameter_group_family
  description = "Postgres parameters for ${local.name}"

  # The application connects with sslmode=require; make the server insist too,
  # so a misconfigured client fails loudly instead of connecting in the clear.
  parameter {
    name  = "rds.force_ssl"
    value = "1"
  }

  lifecycle {
    create_before_destroy = true
  }

  tags = local.tags
}

resource "aws_db_instance" "this" {
  identifier = "${local.name}-db"

  engine         = "postgres"
  engine_version = var.db_engine_version
  instance_class = var.db_instance_class

  allocated_storage     = var.db_allocated_storage
  max_allocated_storage = var.db_allocated_storage * 2
  storage_type          = "gp3"
  storage_encrypted     = true

  db_name  = var.db_name
  username = var.db_username

  # No password argument on purpose — see the note at the top of this file.
  manage_master_user_password = true

  db_subnet_group_name   = aws_db_subnet_group.this.name
  vpc_security_group_ids = [aws_security_group.database.id]
  publicly_accessible    = false
  multi_az               = false

  parameter_group_name = aws_db_parameter_group.this.name

  backup_retention_period = var.db_backup_retention_days
  skip_final_snapshot     = var.db_backup_retention_days == 0
  final_snapshot_identifier = (
    var.db_backup_retention_days == 0 ? null : "${local.name}-final-${formatdate("YYYYMMDDhhmmss", timestamp())}"
  )
  deletion_protection = var.db_deletion_protection

  auto_minor_version_upgrade  = true
  apply_immediately           = var.environment != "prod"
  performance_insights_enabled = false

  tags = merge(local.tags, { Name = "${local.name}-db" })

  lifecycle {
    # final_snapshot_identifier embeds a timestamp, which would otherwise show
    # up as a diff on every single plan.
    ignore_changes = [final_snapshot_identifier]
  }
}
