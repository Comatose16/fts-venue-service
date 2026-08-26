////////////////////////////////////////////////////////////////////////////////
// Shared, account-level resources.
//
// Everything here outlives and is referenced by every environment, so it gets
// its own state file. Apply this once, before any environment.
////////////////////////////////////////////////////////////////////////////////

terraform {
  required_version = ">= 1.10.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
  }

  backend "s3" {
    bucket       = "comatose16-fts-tfstate"
    key          = "shared/terraform.tfstate"
    region       = "us-west-1"
    encrypt      = true
    use_lockfile = true
  }
}

provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      Project   = "fts"
      ManagedBy = "terraform"
    }
  }
}

variable "aws_region" {
  type    = string
  default = "us-west-1"
}

variable "project" {
  type    = string
  default = "fts"
}

# One repository for all environments. Tags carry the environment, which means
# the exact image bytes promoted out of dev are the ones that reach stage.
resource "aws_ecr_repository" "venue_service" {
  name                 = "${var.project}-venue-service"
  image_tag_mutability = "MUTABLE"

  image_scanning_configuration {
    scan_on_push = true
  }
}

resource "aws_ecr_lifecycle_policy" "venue_service" {
  repository = aws_ecr_repository.venue_service.name

  policy = jsonencode({
    rules = [
      {
        rulePriority = 1
        description  = "Expire untagged images after 1 day"
        selection = {
          tagStatus   = "untagged"
          countType   = "sinceImagePushed"
          countUnit   = "days"
          countNumber = 1
        }
        action = { type = "expire" }
      },
      {
        rulePriority = 2
        description  = "Keep the 20 most recent dev images"
        selection = {
          tagStatus     = "tagged"
          tagPatternList = ["dev-*"]
          countType     = "imageCountMoreThan"
          countNumber   = 20
        }
        action = { type = "expire" }
      }
    ]
  })
}

output "ecr_repository_name" {
  value = aws_ecr_repository.venue_service.name
}

output "ecr_repository_url" {
  value = aws_ecr_repository.venue_service.repository_url
}
