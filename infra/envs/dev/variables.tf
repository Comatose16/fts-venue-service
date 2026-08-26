variable "aws_region" {
  type    = string
  default = "us-west-1"
}

variable "ecr_repository_name" {
  description = "Created by infra/shared."
  type        = string
  default     = "fts-venue-service"
}

variable "allowed_ingress_cidrs" {
  description = "Who may reach the dev load balancer."
  type        = list(string)
  default     = ["0.0.0.0/0"]
}

variable "github_actions_role_name" {
  description = "Name (not ARN) of the existing GitHubActions-FTS-Dev OIDC role."
  type        = string
  default     = "GitHubActions-FTS-Dev"
}
