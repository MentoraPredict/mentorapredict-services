mock_provider "aws" {}

variables {
  name                  = "mp-stg-api"
  region                = "us-east-1"
  vpc_id                = "vpc-0123456789abcdef0"
  subnet_ids            = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
  alb_arn               = "arn:aws:elasticloadbalancing:us-east-1:123456789012:loadbalancer/app/example/1234567890123456"
  alb_security_group_id = "sg-0123456789abcdef0"
  backend_uri           = "https://internal.example.test:443"
  backend_port          = 443
  authorizer_lambda_arn = "arn:aws:lambda:us-east-1:123456789012:function:authorizer"
  allowed_origin        = "https://app.example.test"
  usage_plans           = { standard = { rate_limit = 10, burst_limit = 20, quota_limit = 1000 } }
  api_key_plan_bindings = { example = { api_key_id = "example-key-id", plan = "standard" } }
}

run "secured_proxy" {
  command = plan
  assert {
    condition     = aws_api_gateway_method.proxy.authorization == "CUSTOM" && aws_api_gateway_method.proxy.api_key_required && aws_api_gateway_rest_api.this.api_key_source == "AUTHORIZER" && aws_api_gateway_rest_api.this.disable_execute_api_endpoint && aws_api_gateway_authorizer.this.authorizer_result_ttl_in_seconds == 0
    error_message = "The proxy must use the authorizer and usage-plan key without caching authorization."
  }
  assert {
    condition     = aws_api_gateway_integration.proxy.connection_type == "VPC_LINK" && aws_api_gateway_integration.proxy.integration_target == var.alb_arn && aws_api_gateway_integration.proxy.request_parameters["integration.request.header.X-Tenant-Id"] == "context.authorizer.tenantId"
    error_message = "The integration must target the ALB through VPC Link and forward the authorized tenant."
  }
  assert {
    condition     = aws_api_gateway_method.options.authorization == "NONE" && aws_api_gateway_integration_response.options.response_parameters["method.response.header.Access-Control-Allow-Origin"] == "'https://app.example.test'"
    error_message = "CORS preflight must allow only the configured browser origin."
  }
  assert {
    condition     = one(aws_api_gateway_usage_plan.tier["standard"].throttle_settings).burst_limit == 20 && aws_api_gateway_usage_plan_key.tenant["example"].key_id == "example-key-id"
    error_message = "Usage plans must attach only existing API key identifiers."
  }
}

run "reject_insecure_backend" {
  command = plan
  variables {
    backend_uri = "http://internal.example.test"
  }
  expect_failures = [var.backend_uri]
}
