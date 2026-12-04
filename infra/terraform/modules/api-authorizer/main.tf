resource "aws_security_group" "this" {
  name_prefix = "${var.name}-"
  description = "Lambda authorizer traffic to Valkey, the key sets and Secrets Manager"
  vpc_id      = var.vpc_id
}

resource "aws_vpc_security_group_egress_rule" "valkey" {
  security_group_id            = aws_security_group.this.id
  referenced_security_group_id = var.valkey_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = var.valkey_port
  to_port                      = var.valkey_port
}

resource "aws_vpc_security_group_ingress_rule" "valkey" {
  security_group_id            = var.valkey_security_group_id
  referenced_security_group_id = aws_security_group.this.id
  ip_protocol                  = "tcp"
  from_port                    = var.valkey_port
  to_port                      = var.valkey_port
}

# Secrets Manager is reached through the NAT gateway, and so is an issuer outside the network.
resource "aws_vpc_security_group_egress_rule" "https" {
  security_group_id = aws_security_group.this.id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
}

resource "aws_vpc_security_group_egress_rule" "alb" {
  count                        = var.alb_port == 443 ? 0 : 1
  security_group_id            = aws_security_group.this.id
  referenced_security_group_id = var.alb_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = var.alb_port
  to_port                      = var.alb_port
}

resource "aws_vpc_security_group_ingress_rule" "alb" {
  security_group_id            = var.alb_security_group_id
  referenced_security_group_id = aws_security_group.this.id
  ip_protocol                  = "tcp"
  from_port                    = var.alb_port
  to_port                      = var.alb_port
}

resource "aws_cloudwatch_log_group" "this" {
  name              = "/aws/lambda/${var.name}"
  retention_in_days = var.log_retention_days
}

resource "aws_lambda_function" "this" {
  function_name    = var.name
  role             = var.role_arn
  runtime          = "java21"
  handler          = "ec.edu.mentora.authz.interfaces.lambda.AuthorizerHandler::handle"
  architectures    = ["x86_64"]
  filename         = var.package_path
  source_code_hash = filebase64sha256(var.package_path)
  memory_size      = var.memory_size
  # API Gateway waits at most ten seconds for an authorizer.
  timeout = 10

  vpc_config {
    subnet_ids         = var.subnet_ids
    security_group_ids = [aws_security_group.this.id]
  }

  environment {
    variables = {
      AUTHZ_SECRET_ARN = var.secret_arn
      AUTHZ_TRUSTED_ISSUERS = jsonencode({
        for issuer, settings in var.trusted_issuers : issuer => {
          jwksUri            = settings.jwks_uri
          audience           = settings.audience
          maxLifetimeSeconds = settings.max_lifetime_seconds
        }
      })
    }
  }

  depends_on = [aws_cloudwatch_log_group.this]
}
