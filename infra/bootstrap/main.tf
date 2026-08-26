////////////////////////////////////////////////////////////////////////////////
// State backend bootstrap.
//
// Chicken-and-egg: remote state needs a bucket, and the bucket needs state.
// This one config keeps its state on your laptop and creates nothing else, so
// losing it costs you an import, not an outage.
//
// Run once:
//   cd infra/bootstrap
//   terraform init
//   terraform apply -var="state_bucket_name=<globally-unique-name>"
//
// Then put that bucket name into the backend blocks in infra/shared/main.tf
// and infra/envs/dev/backend.tf.
//
// Note there is no DynamoDB table. Terraform 1.10+ locks on S3 directly via
// use_lockfile, which makes the old lock table unnecessary.
////////////////////////////////////////////////////////////////////////////////

terraform {
  required_version = ">= 1.10.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
  }
}

provider "aws" {
  region = var.aws_region
}

variable "aws_region" {
  type    = string
  default = "us-west-1"
}

variable "state_bucket_name" {
  description = "Globally unique S3 bucket name for Terraform state, e.g. comatose16-fts-tfstate"
  type        = string
}

resource "aws_s3_bucket" "state" {
  bucket = var.state_bucket_name

  tags = {
    Name      = var.state_bucket_name
    Project   = "fts"
    ManagedBy = "terraform"
  }

  # State is the one thing you cannot rebuild from this repo.
  lifecycle {
    prevent_destroy = true
  }
}

# Every apply overwrites the state object. Versioning is what lets you recover
# from a bad apply or a corrupted write.
resource "aws_s3_bucket_versioning" "state" {
  bucket = aws_s3_bucket.state.id

  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "state" {
  bucket = aws_s3_bucket.state.id

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_s3_bucket_public_access_block" "state" {
  bucket = aws_s3_bucket.state.id

  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

output "state_bucket_name" {
  value = aws_s3_bucket.state.id
}

output "next_step" {
  value = "Put '${aws_s3_bucket.state.id}' in the backend blocks of infra/shared/main.tf and infra/envs/dev/backend.tf, then run terraform init in each."
}
