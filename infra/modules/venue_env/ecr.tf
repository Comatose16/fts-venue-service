# The image registry is shared across environments — one repository, with the
# environment carried in the tag (dev-<sha>, stage-<sha>, ...). It is created
# once by infra/shared, so every environment only looks it up.
data "aws_ecr_repository" "this" {
  name = var.ecr_repository_name
}
