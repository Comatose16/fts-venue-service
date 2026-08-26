output "service_url" {
  description = "Hit this once the first deploy is green."
  value       = module.dev.service_url
}

output "ecr_repository_url" {
  value = module.dev.ecr_repository_url
}

output "db_endpoint" {
  value = module.dev.db_endpoint
}

output "log_group_name" {
  value = module.dev.log_group_name
}

# terraform output -json github_actions_variables
output "github_actions_variables" {
  description = "Repository variables to set on the GitHub 'development' environment."
  value       = module.dev.github_actions_variables
}
