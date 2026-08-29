# ---------------------------------------------------------------------------
# ECS roles
#
# Two distinct roles, and the distinction matters:
#   execution role - used by the ECS agent, before your code runs, to pull the
#                    image, read secrets, and create log streams.
#   task role      - assumed by your application at runtime. Empty today because
#                    the service calls no AWS APIs. Keep it that way as long as
#                    you can.
# ---------------------------------------------------------------------------

data "aws_iam_policy_document" "ecs_tasks_assume" {
  statement {
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "task_execution" {
  name               = "${local.name}-task-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
  tags               = local.tags
}

resource "aws_iam_role_policy_attachment" "task_execution_managed" {
  role       = aws_iam_role.task_execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

# The managed policy above covers ECR and logs but not Secrets Manager.
data "aws_iam_policy_document" "task_execution_secrets" {
  statement {
    sid       = "ReadDatabaseSecret"
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [aws_db_instance.this.master_user_secret[0].secret_arn]
  }

  statement {
    sid       = "DecryptDatabaseSecret"
    actions   = ["kms:Decrypt"]
    resources = ["*"]

    condition {
      test     = "StringEquals"
      variable = "kms:ViaService"
      values   = ["secretsmanager.${var.aws_region}.amazonaws.com"]
    }
  }
}

resource "aws_iam_role_policy" "task_execution_secrets" {
  name   = "read-database-secret"
  role   = aws_iam_role.task_execution.id
  policy = data.aws_iam_policy_document.task_execution_secrets.json
}

resource "aws_iam_role" "task" {
  name               = "${local.name}-task"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
  tags               = local.tags
}

# ---------------------------------------------------------------------------
# GitHub Actions deploy permissions
#
# Attached to the OIDC role that already exists. The trust policy on that role
# decides *who* may assume it; this decides what they may then do.
# ---------------------------------------------------------------------------

# The deploy workflow has to pass a full ARN to configure-aws-credentials, not
# a role name. Resolving it here means the GitHub variable can be copied from
# the module output instead of being assembled by hand from an account ID.
data "aws_iam_role" "github_actions" {
  count = var.github_actions_role_name == "" ? 0 : 1

  name = var.github_actions_role_name
}

data "aws_iam_policy_document" "github_deploy" {
  statement {
    sid       = "ECRAuth"
    actions   = ["ecr:GetAuthorizationToken"]
    resources = ["*"]
  }

  statement {
    sid = "ECRPushPull"
    actions = [
      "ecr:BatchCheckLayerAvailability",
      "ecr:BatchGetImage",
      "ecr:CompleteLayerUpload",
      "ecr:DescribeImages",
      "ecr:DescribeRepositories",
      "ecr:GetDownloadUrlForLayer",
      "ecr:InitiateLayerUpload",
      "ecr:ListImages",
      "ecr:PutImage",
      "ecr:UploadLayerPart",
    ]
    resources = [data.aws_ecr_repository.this.arn]
  }

  statement {
    sid = "RegisterTaskDefinitions"
    actions = [
      "ecs:DescribeTaskDefinition",
      "ecs:RegisterTaskDefinition",
    ]
    resources = ["*"] # task definition ARNs are revision-scoped; no stable ARN to name
  }

  statement {
    sid = "UpdateThisServiceOnly"
    actions = [
      "ecs:DescribeServices",
      "ecs:UpdateService",
    ]
    resources = [aws_ecs_service.this.id]
  }

  # Without this, RegisterTaskDefinition fails: handing a role to ECS is itself
  # a privileged act, and IAM makes you say so explicitly.
  statement {
    sid     = "PassTaskRolesToEcs"
    actions = ["iam:PassRole"]
    resources = [
      aws_iam_role.task_execution.arn,
      aws_iam_role.task.arn,
    ]

    condition {
      test     = "StringEquals"
      variable = "iam:PassedToService"
      values   = ["ecs-tasks.amazonaws.com"]
    }
  }
}

resource "aws_iam_policy" "github_deploy" {
  count = var.github_actions_role_name == "" ? 0 : 1

  name        = "${local.name}-github-deploy"
  description = "Push images and roll the ${var.environment} ECS service"
  policy      = data.aws_iam_policy_document.github_deploy.json
  tags        = local.tags
}

resource "aws_iam_role_policy_attachment" "github_deploy" {
  count = var.github_actions_role_name == "" ? 0 : 1

  role       = var.github_actions_role_name
  policy_arn = aws_iam_policy.github_deploy[0].arn
}
