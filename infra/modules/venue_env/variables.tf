variable "environment" {
  description = "Environment name. Becomes the Spring profile and the suffix on every resource name."
  type        = string
}

variable "project" {
  description = "Short project prefix for resource names."
  type        = string
  default     = "fts"
}

variable "aws_region" {
  description = "Region this environment lives in."
  type        = string
}

variable "vpc_cidr" {
  description = "CIDR for this environment's VPC. Keep environments non-overlapping so they can be peered later."
  type        = string
}

variable "allowed_ingress_cidrs" {
  description = "Who may reach the load balancer. Defaults to the open internet; narrow this to your office or home IP for dev."
  type        = list(string)
  default     = ["0.0.0.0/0"]
}

# ---------------------------------------------------------------------------
# Database
# ---------------------------------------------------------------------------

variable "db_instance_class" {
  type    = string
  default = "db.t4g.micro"
}

variable "db_allocated_storage" {
  type    = number
  default = 20
}

variable "db_engine_version" {
  description = "Major version is enough; RDS resolves the latest matching minor."
  type        = string
  default     = "17"
}

variable "db_parameter_group_family" {
  type    = string
  default = "postgres17"
}

variable "db_name" {
  type = string
}

variable "db_username" {
  type    = string
  default = "fts_admin"
}

variable "db_backup_retention_days" {
  description = "0 disables automated backups. Fine for dev, never for prod."
  type        = number
  default     = 0
}

variable "db_deletion_protection" {
  type    = bool
  default = false
}

# ---------------------------------------------------------------------------
# Service
# ---------------------------------------------------------------------------

variable "task_cpu" {
  description = "Fargate CPU units. 512 = 0.5 vCPU."
  type        = number
  default     = 512
}

variable "task_memory" {
  description = "Fargate memory in MiB. Must be a legal pairing with task_cpu."
  type        = number
  default     = 1024
}

variable "desired_count" {
  type    = number
  default = 1
}

variable "use_fargate_spot" {
  description = "Spot is ~70% cheaper and can be reclaimed with two minutes' notice. Correct for dev, not for prod."
  type        = bool
  default     = true
}

variable "log_retention_days" {
  type    = number
  default = 14
}

variable "app_port" {
  type    = number
  default = 8080
}

variable "management_port" {
  description = "Actuator port. Deliberately not app_port, so metrics never ride the public listener."
  type        = number
  default     = 8081
}

variable "health_check_path" {
  type    = string
  default = "/actuator/health/readiness"
}

variable "container_image" {
  description = <<-EOT
    Image for the bootstrap task definition only. CI replaces it on every deploy.

    The placeholder has to stay running rather than exit — busybox and friends
    terminate immediately, which reads as a crash loop. nginx sits there quietly.
    It will never pass the /actuator health check, so the target stays unhealthy
    and ECS recycles the task every few minutes until the first real deploy
    lands. That is expected, and it fixes itself.

    Do not add a `command` override to work around this: CI's render step swaps
    only the image field, so the override would survive into the real task
    definition and stop the application from starting.
  EOT
  type        = string
  default     = "public.ecr.aws/nginx/nginx:stable-alpine"
}

variable "extra_environment" {
  description = "Additional plain environment variables for the container."
  type        = map(string)
  default     = {}
}

# ---------------------------------------------------------------------------
# CI/CD
# ---------------------------------------------------------------------------

variable "github_actions_role_name" {
  description = "Name of the existing GitHub Actions OIDC role for this environment. The module attaches an ECR + ECS deploy policy to it. Leave empty to skip."
  type        = string
  default     = ""
}

variable "tags" {
  type    = map(string)
  default = {}
}

variable "ecr_repository_name" {
  description = "Name of the shared ECR repository created by infra/shared."
  type        = string
}
