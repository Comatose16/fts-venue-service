output "alb_dns_name" {
  description = "Public hostname for the environment."
  value       = aws_lb.this.dns_name
}

output "service_url" {
  value = "http://${aws_lb.this.dns_name}"
}

output "ecr_repository_url" {
  value = data.aws_ecr_repository.this.repository_url
}

output "ecs_cluster_name" {
  value = aws_ecs_cluster.this.name
}

output "ecs_service_name" {
  value = aws_ecs_service.this.name
}

output "task_definition_family" {
  value = aws_ecs_task_definition.this.family
}

output "container_name" {
  value = "venue-service"
}

output "log_group_name" {
  value = aws_cloudwatch_log_group.this.name
}

output "db_endpoint" {
  value = aws_db_instance.this.address
}

output "db_secret_arn" {
  description = "Secrets Manager ARN holding the RDS-generated master credentials."
  value       = aws_db_instance.this.master_user_secret[0].secret_arn
}

output "github_actions_variables" {
  description = "Copy these into the GitHub environment as repository variables."
  value = {
    AWS_ROLE_ARN        = var.github_actions_role_name == "" ? "" : data.aws_iam_role.github_actions[0].arn
    AWS_REGION          = var.aws_region
    ECR_REPOSITORY      = data.aws_ecr_repository.this.name
    ECS_CLUSTER         = aws_ecs_cluster.this.name
    ECS_SERVICE         = aws_ecs_service.this.name
    ECS_TASK_FAMILY     = aws_ecs_task_definition.this.family
    ECS_CONTAINER_NAME  = "venue-service"
  }
}
