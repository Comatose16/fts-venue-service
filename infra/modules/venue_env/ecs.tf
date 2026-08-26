resource "aws_cloudwatch_log_group" "this" {
  name              = "/ecs/${local.name}"
  retention_in_days = var.log_retention_days
  tags              = local.tags
}

resource "aws_ecs_cluster" "this" {
  name = "${local.name}-cluster"

  setting {
    name  = "containerInsights"
    value = var.environment == "prod" ? "enhanced" : "disabled"
  }

  tags = local.tags
}

resource "aws_ecs_cluster_capacity_providers" "this" {
  cluster_name       = aws_ecs_cluster.this.name
  capacity_providers = ["FARGATE", "FARGATE_SPOT"]

  default_capacity_provider_strategy {
    capacity_provider = var.use_fargate_spot ? "FARGATE_SPOT" : "FARGATE"
    weight            = 1
    base              = 0
  }
}

resource "aws_ecs_task_definition" "this" {
  family                   = local.name
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = var.task_cpu
  memory                   = var.task_memory
  execution_role_arn       = aws_iam_role.task_execution.arn
  task_role_arn            = aws_iam_role.task.arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  container_definitions = jsonencode([
    {
      name      = "venue-service"
      image     = var.container_image
      essential = true

      portMappings = [
        { containerPort = var.app_port, protocol = "tcp" },
        { containerPort = var.management_port, protocol = "tcp" },
      ]

      environment = [
        for key, value in merge(
          {
            SPRING_PROFILES_ACTIVE = var.environment
            DB_HOST                = aws_db_instance.this.address
            DB_PORT                = tostring(aws_db_instance.this.port)
            DB_NAME                = var.db_name
            DB_USERNAME            = var.db_username
            JAVA_TOOL_OPTIONS      = "-XX:MaxRAMPercentage=75"
          },
          var.extra_environment
        ) : { name = key, value = value }
      ]

      # RDS writes the generated password into Secrets Manager as JSON. The
      # ::password:: suffix pulls that one field out, so the container sees a
      # plain value and the secret never appears in the task definition.
      secrets = [
        {
          name      = "DB_PASSWORD"
          valueFrom = "${aws_db_instance.this.master_user_secret[0].secret_arn}:password::"
        }
      ]

      logConfiguration = {
        logDriver = "awslogs"
        options = {
          "awslogs-group"         = aws_cloudwatch_log_group.this.name
          "awslogs-region"        = var.aws_region
          "awslogs-stream-prefix" = "venue-service"
        }
      }
    }
  ])

  tags = local.tags
}

resource "aws_ecs_service" "this" {
  name            = local.name
  cluster         = aws_ecs_cluster.this.id
  task_definition = aws_ecs_task_definition.this.arn
  desired_count   = var.desired_count

  capacity_provider_strategy {
    capacity_provider = var.use_fargate_spot ? "FARGATE_SPOT" : "FARGATE"
    weight            = 1
    base              = 0
  }

  network_configuration {
    subnets = aws_subnet.public[*].id
    # No NAT gateway in this environment, so the task needs its own route to
    # ECR and Secrets Manager. The security group is what keeps it private.
    assign_public_ip = true
    security_groups  = [aws_security_group.service.id]
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.this.arn
    container_name   = "venue-service"
    container_port   = var.app_port
  }

  # Boot plus Flyway on a cold t4g.micro is not instant. Without this the load
  # balancer would kill the task before it ever finished migrating.
  health_check_grace_period_seconds = 120

  # A deploy that never goes healthy rolls itself back instead of sitting in a
  # crash loop until someone notices.
  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  wait_for_steady_state = false

  depends_on = [aws_lb_listener.http]

  tags = local.tags

  lifecycle {
    # CI registers a new task definition revision on every deploy. Without this,
    # the next terraform apply would helpfully roll the service back to whatever
    # image was current when infrastructure was last applied.
    ignore_changes = [task_definition, desired_count]
  }
}
