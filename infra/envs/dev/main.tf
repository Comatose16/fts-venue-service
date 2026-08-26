provider "aws" {
  region = var.aws_region
}

module "dev" {
  source = "../../modules/venue_env"

  environment = "dev"
  aws_region  = var.aws_region

  # 10.20.0.0/16 for dev. Give stage and prod their own non-overlapping ranges
  # so these VPCs can be peered later without renumbering anything.
  vpc_cidr = "10.20.0.0/16"

  # Dev is reachable from anywhere by default. Narrow this to your own IP
  # (e.g. ["203.0.113.4/32"]) once you stop needing to share links.
  allowed_ingress_cidrs = var.allowed_ingress_cidrs

  ecr_repository_name = var.ecr_repository_name

  db_name                  = "fts_dev"
  db_instance_class        = "db.t4g.micro"
  db_backup_retention_days = 0
  db_deletion_protection   = false

  task_cpu         = 512
  task_memory      = 1024
  desired_count    = 1
  use_fargate_spot = true

  github_actions_role_name = var.github_actions_role_name
}
