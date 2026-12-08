data "aws_partition" "current" {}

locals {
  origin         = "https://${aws_api_gateway_rest_api.this.id}.execute-api.${var.region}.amazonaws.com"
  allowed_origin = var.allowed_origin == null ? local.origin : var.allowed_origin
  # The web renews its sessions with a cookie and a header of its own, so the browser needs both
  # allowed. Credentials only work with one explicit origin.
  allowed_headers = "'Authorization,Content-Type,X-Mentora-CSRF'"
  cors_headers = {
    "gatewayresponse.header.Access-Control-Allow-Origin"      = "'${local.allowed_origin}'"
    "gatewayresponse.header.Access-Control-Allow-Headers"     = local.allowed_headers
    "gatewayresponse.header.Access-Control-Allow-Methods"     = "'GET,POST,PUT,PATCH,DELETE,OPTIONS'"
    "gatewayresponse.header.Access-Control-Allow-Credentials" = "'true'"
  }

  public_segments = { for path, method in var.public_routes : path => split("/", trimprefix(path, "/")) }
  first_level     = toset([for segments in values(local.public_segments) : segments[0]])
  second_level    = toset([for segments in values(local.public_segments) : join("/", slice(segments, 0, 2))])
  third_level     = toset([for segments in values(local.public_segments) : join("/", segments) if length(segments) == 3])
  # Folders between the root and a public route. Each one gets its own protected proxy, so the
  # other routes below it stay behind the authorizer.
  folders = setunion(
    local.first_level,
    toset([for segments in values(local.public_segments) : join("/", slice(segments, 0, 2)) if length(segments) == 3])
  )
  resource_ids = merge(
    { for path, resource in aws_api_gateway_resource.first_level : path => resource.id },
    { for path, resource in aws_api_gateway_resource.second_level : path => resource.id },
    { for path, resource in aws_api_gateway_resource.third_level : path => resource.id }
  )
  public_resource_ids = { for path, segments in local.public_segments : path => local.resource_ids[join("/", segments)] }
  # Resources besides the root proxy that need to answer the browser preflight.
  preflight_resource_ids = merge(
    local.public_resource_ids,
    { for folder, resource in aws_api_gateway_resource.folder_proxy : "/${folder}/{proxy+}" => resource.id }
  )
}

resource "aws_security_group" "vpc_link" {
  name_prefix = "${var.name}-vpclink-"
  description = "API Gateway VPC Link traffic to the internal ALB"
  vpc_id      = var.vpc_id
}

resource "aws_vpc_security_group_egress_rule" "alb" {
  security_group_id            = aws_security_group.vpc_link.id
  referenced_security_group_id = var.alb_security_group_id
  ip_protocol                  = "tcp"
  from_port                    = var.backend_port
  to_port                      = var.backend_port
}

resource "aws_vpc_security_group_ingress_rule" "vpc_link" {
  security_group_id            = var.alb_security_group_id
  referenced_security_group_id = aws_security_group.vpc_link.id
  ip_protocol                  = "tcp"
  from_port                    = var.backend_port
  to_port                      = var.backend_port
}

resource "aws_apigatewayv2_vpc_link" "this" {
  name               = "${var.name}-vpc-link"
  subnet_ids         = var.subnet_ids
  security_group_ids = [aws_security_group.vpc_link.id]
}

resource "aws_api_gateway_rest_api" "this" {
  name                         = var.name
  api_key_source               = "AUTHORIZER"
  disable_execute_api_endpoint = !var.enable_default_endpoint
  endpoint_configuration {
    types = ["REGIONAL"]
  }
}

resource "aws_api_gateway_authorizer" "this" {
  name                             = "access-token"
  rest_api_id                      = aws_api_gateway_rest_api.this.id
  type                             = "TOKEN"
  identity_source                  = "method.request.header.Authorization"
  authorizer_uri                   = "arn:${data.aws_partition.current.partition}:apigateway:${var.region}:lambda:path/2015-03-31/functions/${var.authorizer_lambda_arn}/invocations"
  authorizer_result_ttl_in_seconds = 0
}

resource "aws_lambda_permission" "authorizer" {
  statement_id  = "AllowAPIGateway-${aws_api_gateway_rest_api.this.id}"
  action        = "lambda:InvokeFunction"
  function_name = var.authorizer_lambda_arn
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_api_gateway_rest_api.this.execution_arn}/authorizers/${aws_api_gateway_authorizer.this.id}"
}

resource "aws_api_gateway_resource" "proxy" {
  rest_api_id = aws_api_gateway_rest_api.this.id
  parent_id   = aws_api_gateway_rest_api.this.root_resource_id
  path_part   = "{proxy+}"
}

resource "aws_api_gateway_method" "proxy" {
  rest_api_id      = aws_api_gateway_rest_api.this.id
  resource_id      = aws_api_gateway_resource.proxy.id
  http_method      = "ANY"
  authorization    = "CUSTOM"
  authorizer_id    = aws_api_gateway_authorizer.this.id
  api_key_required = true
  request_parameters = {
    "method.request.path.proxy" = true
  }
}

resource "aws_api_gateway_integration" "proxy" {
  rest_api_id             = aws_api_gateway_rest_api.this.id
  resource_id             = aws_api_gateway_resource.proxy.id
  http_method             = aws_api_gateway_method.proxy.http_method
  integration_http_method = "ANY"
  type                    = "HTTP_PROXY"
  connection_type         = "VPC_LINK"
  connection_id           = aws_apigatewayv2_vpc_link.this.id
  integration_target      = var.alb_arn
  uri                     = "${var.backend_uri}/{proxy}"
  request_parameters = {
    "integration.request.path.proxy"         = "method.request.path.proxy"
    "integration.request.header.X-Tenant-Id" = "context.authorizer.tenantId"
  }
}

resource "aws_api_gateway_method" "options" {
  rest_api_id   = aws_api_gateway_rest_api.this.id
  resource_id   = aws_api_gateway_resource.proxy.id
  http_method   = "OPTIONS"
  authorization = "NONE"
}

resource "aws_api_gateway_integration" "options" {
  rest_api_id = aws_api_gateway_rest_api.this.id
  resource_id = aws_api_gateway_resource.proxy.id
  http_method = aws_api_gateway_method.options.http_method
  type        = "MOCK"
  request_templates = {
    "application/json" = jsonencode({ statusCode = 200 })
  }
}

resource "aws_api_gateway_method_response" "options" {
  rest_api_id = aws_api_gateway_rest_api.this.id
  resource_id = aws_api_gateway_resource.proxy.id
  http_method = aws_api_gateway_method.options.http_method
  status_code = "200"
  response_parameters = {
    "method.response.header.Access-Control-Allow-Origin"      = true
    "method.response.header.Access-Control-Allow-Headers"     = true
    "method.response.header.Access-Control-Allow-Methods"     = true
    "method.response.header.Access-Control-Allow-Credentials" = true
  }
}

resource "aws_api_gateway_integration_response" "options" {
  rest_api_id = aws_api_gateway_rest_api.this.id
  resource_id = aws_api_gateway_resource.proxy.id
  http_method = aws_api_gateway_method.options.http_method
  status_code = aws_api_gateway_method_response.options.status_code
  response_parameters = {
    "method.response.header.Access-Control-Allow-Origin"      = "'${local.allowed_origin}'"
    "method.response.header.Access-Control-Allow-Headers"     = local.allowed_headers
    "method.response.header.Access-Control-Allow-Methods"     = "'GET,POST,PUT,PATCH,DELETE,OPTIONS'"
    "method.response.header.Access-Control-Allow-Credentials" = "'true'"
  }
  depends_on = [aws_api_gateway_integration.options]
}

# Routes that are called without a token: published without authorizer or API key. The header that
# carries the institution is always replaced, so a client cannot send its own.
resource "aws_api_gateway_resource" "first_level" {
  for_each    = local.first_level
  rest_api_id = aws_api_gateway_rest_api.this.id
  parent_id   = aws_api_gateway_rest_api.this.root_resource_id
  path_part   = each.value
}

resource "aws_api_gateway_resource" "second_level" {
  for_each    = local.second_level
  rest_api_id = aws_api_gateway_rest_api.this.id
  parent_id   = aws_api_gateway_resource.first_level[split("/", each.value)[0]].id
  path_part   = split("/", each.value)[1]
}

resource "aws_api_gateway_resource" "third_level" {
  for_each    = local.third_level
  rest_api_id = aws_api_gateway_rest_api.this.id
  parent_id   = aws_api_gateway_resource.second_level[join("/", slice(split("/", each.value), 0, 2))].id
  path_part   = split("/", each.value)[2]
}

resource "aws_api_gateway_method" "public" {
  for_each      = var.public_routes
  rest_api_id   = aws_api_gateway_rest_api.this.id
  resource_id   = local.public_resource_ids[each.key]
  http_method   = each.value
  authorization = "NONE"
}

resource "aws_api_gateway_integration" "public" {
  for_each                = var.public_routes
  rest_api_id             = aws_api_gateway_rest_api.this.id
  resource_id             = local.public_resource_ids[each.key]
  http_method             = aws_api_gateway_method.public[each.key].http_method
  integration_http_method = each.value
  type                    = "HTTP_PROXY"
  connection_type         = "VPC_LINK"
  connection_id           = aws_apigatewayv2_vpc_link.this.id
  integration_target      = var.alb_arn
  uri                     = "${var.backend_uri}${each.key}"
  request_parameters = {
    "integration.request.header.X-Tenant-Id" = "'none'"
  }
}

resource "aws_api_gateway_resource" "folder_proxy" {
  for_each    = local.folders
  rest_api_id = aws_api_gateway_rest_api.this.id
  parent_id   = local.resource_ids[each.value]
  path_part   = "{proxy+}"
}

resource "aws_api_gateway_method" "folder_proxy" {
  for_each         = local.folders
  rest_api_id      = aws_api_gateway_rest_api.this.id
  resource_id      = aws_api_gateway_resource.folder_proxy[each.value].id
  http_method      = "ANY"
  authorization    = "CUSTOM"
  authorizer_id    = aws_api_gateway_authorizer.this.id
  api_key_required = true
  request_parameters = {
    "method.request.path.proxy" = true
  }
}

resource "aws_api_gateway_integration" "folder_proxy" {
  for_each                = local.folders
  rest_api_id             = aws_api_gateway_rest_api.this.id
  resource_id             = aws_api_gateway_resource.folder_proxy[each.value].id
  http_method             = aws_api_gateway_method.folder_proxy[each.value].http_method
  integration_http_method = "ANY"
  type                    = "HTTP_PROXY"
  connection_type         = "VPC_LINK"
  connection_id           = aws_apigatewayv2_vpc_link.this.id
  integration_target      = var.alb_arn
  uri                     = "${var.backend_uri}/${each.value}/{proxy}"
  request_parameters = {
    "integration.request.path.proxy"         = "method.request.path.proxy"
    "integration.request.header.X-Tenant-Id" = "context.authorizer.tenantId"
  }
}

resource "aws_api_gateway_method" "preflight" {
  for_each      = toset(concat(keys(var.public_routes), [for folder in local.folders : "/${folder}/{proxy+}"]))
  rest_api_id   = aws_api_gateway_rest_api.this.id
  resource_id   = local.preflight_resource_ids[each.value]
  http_method   = "OPTIONS"
  authorization = "NONE"
}

resource "aws_api_gateway_integration" "preflight" {
  for_each    = aws_api_gateway_method.preflight
  rest_api_id = aws_api_gateway_rest_api.this.id
  resource_id = each.value.resource_id
  http_method = each.value.http_method
  type        = "MOCK"
  request_templates = {
    "application/json" = jsonencode({ statusCode = 200 })
  }
}

resource "aws_api_gateway_method_response" "preflight" {
  for_each    = aws_api_gateway_method.preflight
  rest_api_id = aws_api_gateway_rest_api.this.id
  resource_id = each.value.resource_id
  http_method = each.value.http_method
  status_code = "200"
  response_parameters = {
    "method.response.header.Access-Control-Allow-Origin"      = true
    "method.response.header.Access-Control-Allow-Headers"     = true
    "method.response.header.Access-Control-Allow-Methods"     = true
    "method.response.header.Access-Control-Allow-Credentials" = true
  }
}

resource "aws_api_gateway_integration_response" "preflight" {
  for_each    = aws_api_gateway_method_response.preflight
  rest_api_id = aws_api_gateway_rest_api.this.id
  resource_id = each.value.resource_id
  http_method = each.value.http_method
  status_code = each.value.status_code
  response_parameters = {
    "method.response.header.Access-Control-Allow-Origin"      = "'${local.allowed_origin}'"
    "method.response.header.Access-Control-Allow-Headers"     = local.allowed_headers
    "method.response.header.Access-Control-Allow-Methods"     = "'GET,POST,PUT,PATCH,DELETE,OPTIONS'"
    "method.response.header.Access-Control-Allow-Credentials" = "'true'"
  }
  depends_on = [aws_api_gateway_integration.preflight]
}

resource "aws_api_gateway_gateway_response" "cors" {
  for_each            = toset(["DEFAULT_4XX", "DEFAULT_5XX"])
  rest_api_id         = aws_api_gateway_rest_api.this.id
  response_type       = each.value
  response_parameters = local.cors_headers
}

# The web application: public static files in an S3 website, which only speaks HTTP. Publishing them
# here gives the browser HTTPS and the same address as the API, which its session cookie needs.
resource "aws_api_gateway_resource" "web" {
  for_each    = var.web_path == null ? toset([]) : toset(["root"])
  rest_api_id = aws_api_gateway_rest_api.this.id
  parent_id   = aws_api_gateway_rest_api.this.root_resource_id
  path_part   = var.web_path
}

resource "aws_api_gateway_resource" "web_files" {
  for_each    = aws_api_gateway_resource.web
  rest_api_id = aws_api_gateway_rest_api.this.id
  parent_id   = each.value.id
  path_part   = "{proxy+}"
}

locals {
  web_routes = var.web_path == null ? {} : {
    root  = { resource_id = aws_api_gateway_resource.web["root"].id, file = "index.html" }
    files = { resource_id = aws_api_gateway_resource.web_files["root"].id, file = "{proxy}" }
  }
}

resource "aws_api_gateway_method" "web" {
  for_each           = local.web_routes
  rest_api_id        = aws_api_gateway_rest_api.this.id
  resource_id        = each.value.resource_id
  http_method        = "GET"
  authorization      = "NONE"
  request_parameters = each.key == "files" ? { "method.request.path.proxy" = true } : {}
}

resource "aws_api_gateway_integration" "web" {
  for_each                = local.web_routes
  rest_api_id             = aws_api_gateway_rest_api.this.id
  resource_id             = each.value.resource_id
  http_method             = aws_api_gateway_method.web[each.key].http_method
  integration_http_method = "GET"
  type                    = "HTTP_PROXY"
  uri                     = "${var.web_origin}/${each.value.file}"
  request_parameters      = each.key == "files" ? { "integration.request.path.proxy" = "method.request.path.proxy" } : {}
}

# The authorizer fails on purpose when it cannot decide: the contract answers that with 503.
resource "aws_api_gateway_gateway_response" "authorizer" {
  for_each            = toset(["AUTHORIZER_FAILURE", "AUTHORIZER_CONFIGURATION_ERROR"])
  rest_api_id         = aws_api_gateway_rest_api.this.id
  response_type       = each.value
  status_code         = "503"
  response_parameters = local.cors_headers
}

resource "aws_api_gateway_deployment" "this" {
  rest_api_id = aws_api_gateway_rest_api.this.id
  triggers = {
    redeployment = sha1(jsonencode({
      resource    = aws_api_gateway_resource.proxy.id
      method      = aws_api_gateway_method.proxy
      integration = aws_api_gateway_integration.proxy
      authorizer  = aws_api_gateway_authorizer.this
      options     = aws_api_gateway_integration_response.options
      errors      = aws_api_gateway_gateway_response.cors
      failures    = aws_api_gateway_gateway_response.authorizer
      public      = aws_api_gateway_integration.public
      folders     = aws_api_gateway_integration.folder_proxy
      preflights  = aws_api_gateway_integration_response.preflight
      web         = aws_api_gateway_integration.web
    }))
  }
  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_api_gateway_stage" "this" {
  rest_api_id   = aws_api_gateway_rest_api.this.id
  deployment_id = aws_api_gateway_deployment.this.id
  stage_name    = var.stage_name
}

resource "aws_api_gateway_usage_plan" "tier" {
  for_each = var.usage_plans
  name     = "${var.name}-${each.key}"
  api_stages {
    api_id = aws_api_gateway_rest_api.this.id
    stage  = aws_api_gateway_stage.this.stage_name
  }
  throttle_settings {
    rate_limit  = each.value.rate_limit
    burst_limit = each.value.burst_limit
  }
  dynamic "quota_settings" {
    for_each = each.value.quota_limit == null ? [] : [each.value.quota_limit]
    content {
      limit  = quota_settings.value
      period = each.value.quota_period
    }
  }
}

resource "aws_api_gateway_usage_plan_key" "tenant" {
  for_each = {
    for name, binding in var.api_key_plan_bindings : name => binding
    if contains(keys(var.usage_plans), binding.plan)
  }
  key_id        = each.value.api_key_id
  key_type      = "API_KEY"
  usage_plan_id = aws_api_gateway_usage_plan.tier[each.value.plan].id
}
