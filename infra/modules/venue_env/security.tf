# ---------------------------------------------------------------------------
# Security groups
#
# One chain, each link referencing the one before it rather than a CIDR:
#   internet -> alb -> service -> database
# ---------------------------------------------------------------------------

resource "aws_security_group" "alb" {
  name        = "${local.name}-alb"
  description = "Public entry point for ${local.name}"
  vpc_id      = aws_vpc.this.id

  tags = merge(local.tags, { Name = "${local.name}-alb-sg" })
}

resource "aws_vpc_security_group_ingress_rule" "alb_http" {
  count = length(var.allowed_ingress_cidrs)

  security_group_id = aws_security_group.alb.id
  description       = "HTTP from allowed clients"
  cidr_ipv4         = var.allowed_ingress_cidrs[count.index]
  from_port         = 80
  to_port           = 80
  ip_protocol       = "tcp"
}

resource "aws_vpc_security_group_egress_rule" "alb_all" {
  security_group_id = aws_security_group.alb.id
  description       = "Forward to targets"
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "-1"
}

resource "aws_security_group" "service" {
  name        = "${local.name}-service"
  description = "Fargate tasks for ${local.name}"
  vpc_id      = aws_vpc.this.id

  tags = merge(local.tags, { Name = "${local.name}-service-sg" })
}

resource "aws_vpc_security_group_ingress_rule" "service_app" {
  security_group_id            = aws_security_group.service.id
  description                  = "API traffic from the load balancer only"
  referenced_security_group_id = aws_security_group.alb.id
  from_port                    = var.app_port
  to_port                      = var.app_port
  ip_protocol                  = "tcp"
}

# The target group health-checks 8081 while serving traffic on 8080, so the
# load balancer needs to reach both. Nothing else does.
resource "aws_vpc_security_group_ingress_rule" "service_management" {
  security_group_id            = aws_security_group.service.id
  description                  = "Actuator health checks from the load balancer only"
  referenced_security_group_id = aws_security_group.alb.id
  from_port                    = var.management_port
  to_port                      = var.management_port
  ip_protocol                  = "tcp"
}

resource "aws_vpc_security_group_egress_rule" "service_all" {
  security_group_id = aws_security_group.service.id
  description       = "Pull images from ECR, read secrets, ship logs"
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "-1"
}

resource "aws_security_group" "database" {
  name        = "${local.name}-db"
  description = "Postgres for ${local.name}"
  vpc_id      = aws_vpc.this.id

  tags = merge(local.tags, { Name = "${local.name}-db-sg" })
}

resource "aws_vpc_security_group_ingress_rule" "database_postgres" {
  security_group_id            = aws_security_group.database.id
  description                  = "Postgres from the service tasks only"
  referenced_security_group_id = aws_security_group.service.id
  from_port                    = 5432
  to_port                      = 5432
  ip_protocol                  = "tcp"
}
