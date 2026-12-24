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
  allowed_origin        = "https://app.example.test"
  throttle              = { rate_limit = 10, burst_limit = 20 }
}

run "proxy_checks_no_token" {
  command = plan
  assert {
    condition     = aws_api_gateway_method.proxy.authorization == "NONE" && aws_api_gateway_method.proxy.api_key_required != true && aws_api_gateway_rest_api.this.disable_execute_api_endpoint
    error_message = "The services authorize each request; the gateway asks for nothing."
  }
  assert {
    condition     = aws_api_gateway_integration.proxy.connection_type == "VPC_LINK" && aws_api_gateway_integration.proxy.integration_target == var.alb_arn && aws_api_gateway_integration.proxy.request_parameters["integration.request.header.X-Tenant-Id"] == "'none'"
    error_message = "The integration must target the ALB through VPC Link and drop the institution header of the client."
  }
  assert {
    condition     = aws_api_gateway_method.options.authorization == "NONE" && aws_api_gateway_integration_response.options.response_parameters["method.response.header.Access-Control-Allow-Origin"] == "'https://app.example.test'"
    error_message = "CORS preflight must allow only the configured browser origin."
  }
  assert {
    condition     = aws_api_gateway_integration_response.options.response_parameters["method.response.header.Access-Control-Allow-Credentials"] == "'true'" && strcontains(aws_api_gateway_integration_response.options.response_parameters["method.response.header.Access-Control-Allow-Headers"], "X-Mentora-CSRF")
    error_message = "The browser needs credentials and the CSRF header to renew a session of the web."
  }
  assert {
    condition     = one(aws_api_gateway_method_settings.all.settings).throttling_rate_limit == 10 && one(aws_api_gateway_method_settings.all.settings).throttling_burst_limit == 20 && aws_api_gateway_method_settings.all.method_path == "*/*"
    error_message = "Every method of the stage must be throttled."
  }
}

run "traced_stage" {
  command = plan
  assert {
    condition     = aws_api_gateway_stage.this.xray_tracing_enabled
    error_message = "The stage must be traced with X-Ray."
  }
}

run "public_routes_and_the_rest" {
  command = plan
  assert {
    condition     = toset(keys(aws_api_gateway_method.public)) == toset(["/v1/login-methods", "/oauth2/jwks", "/v1/emergency-sessions", "/v1/sessions", "/v1/sessions/renewal", "/v1/sessions/closure", "/v1/redirect-sign-ins", "/v1/redirect-sign-ins/callback", "/v1/redirect-sign-ins/sessions"]) && alltrue([for method in aws_api_gateway_method.public : method.authorization == "NONE"])
    error_message = "Activation is not one of the published routes without a token."
  }
  assert {
    condition     = alltrue([for integration in concat(values(aws_api_gateway_integration.public), values(aws_api_gateway_integration.folder_proxy)) : integration.request_parameters["integration.request.header.X-Tenant-Id"] == "'none'"])
    error_message = "A client must not choose the institution header."
  }
  assert {
    condition     = toset(keys(aws_api_gateway_method.folder_proxy)) == toset(["v1", "oauth2", "v1/sessions", "v1/redirect-sign-ins"])
    error_message = "Every other route next to a public one must still be published."
  }
  assert {
    condition     = toset(keys(aws_api_gateway_method.closed)) == toset(["auth", "v1/emergency-activations", "v1/emergency-activations itself"]) && alltrue([for integration in aws_api_gateway_integration.closed : integration.type == "MOCK"])
    error_message = "The activation of the first account must not be reached from outside."
  }
  assert {
    condition     = alltrue([for response in aws_api_gateway_gateway_response.cors : response.response_templates["application/json"] == "{\"message\":$context.error.messageString}"])
    error_message = "The body API Gateway adds by itself must be declared, or the next apply fails."
  }
}

run "reject_a_public_proxy" {
  command = plan
  variables {
    public_routes = { "/v1/{proxy+}" = "GET" }
  }
  expect_failures = [var.public_routes]
}

run "plain_http_to_the_internal_alb" {
  command = plan
  variables {
    backend_uri  = "http://internal.example.test"
    backend_port = 80
  }
  assert {
    condition     = aws_api_gateway_integration.proxy.uri == "http://internal.example.test/{proxy}"
    error_message = "Without a domain the gateway reaches the internal ALB by HTTP."
  }
}

run "reject_a_backend_with_a_path" {
  command = plan
  variables {
    backend_uri = "https://internal.example.test/api"
  }
  expect_failures = [var.backend_uri]
}

run "no_web_unless_asked" {
  command = plan
  assert {
    condition     = length(aws_api_gateway_method.web) == 0
    error_message = "No web is published by default."
  }
}

run "web_from_its_bucket" {
  command = plan
  variables {
    web_path   = "web"
    web_origin = "http://example-web.s3-website-us-east-1.amazonaws.com"
  }
  assert {
    condition     = alltrue([for method in aws_api_gateway_method.web : method.authorization == "NONE" && method.http_method == "GET"])
    error_message = "The web is only read."
  }
  assert {
    condition     = aws_api_gateway_integration.web["root"].uri == "http://example-web.s3-website-us-east-1.amazonaws.com/index.html" && aws_api_gateway_integration.web["files"].uri == "http://example-web.s3-website-us-east-1.amazonaws.com/{proxy}"
    error_message = "The web comes from its bucket and not from the load balancer of the API."
  }
}

run "reject_a_web_without_files" {
  command = plan
  variables {
    web_path = "web"
  }
  expect_failures = [var.web_origin]
}

run "reject_a_web_over_the_api" {
  command = plan
  variables {
    web_path   = "v1"
    web_origin = "http://example-web.s3-website-us-east-1.amazonaws.com"
  }
  expect_failures = [var.web_path]
}

run "only_the_sign_in_pages_of_keycloak_are_published" {
  command = plan
  variables {
    keycloak_realm = "mentora"
  }
  assert {
    condition     = toset([for integration in aws_api_gateway_integration.auth_pages : integration.uri]) == toset(["https://internal.example.test:443/auth/realms/mentora/{proxy}", "https://internal.example.test:443/auth/resources/{proxy}"])
    error_message = "Only the realm of the institution and the styles of its pages reach Keycloak."
  }
  assert {
    condition     = alltrue([for integration in aws_api_gateway_integration.auth_pages : integration.request_parameters["integration.request.header.Forwarded"] == "'proto=https'"])
    error_message = "Keycloak must know that the browser came over HTTPS."
  }
  assert {
    condition     = toset(keys(aws_api_gateway_method.closed)) == toset(["auth", "auth/realms", "v1/emergency-activations", "v1/emergency-activations itself"]) && alltrue([for integration in aws_api_gateway_integration.closed : integration.type == "MOCK"])
    error_message = "The console and the master realm must not fall through to the open proxy."
  }
  assert {
    condition     = contains(aws_api_gateway_rest_api.this.binary_media_types, "*/*") && alltrue([for integration in aws_api_gateway_integration.preflight : integration.content_handling == "CONVERT_TO_TEXT"])
    error_message = "Fonts and images must pass unchanged without breaking the preflight."
  }
}

run "reject_publishing_the_master_realm" {
  command = plan
  variables {
    keycloak_realm = "master"
  }
  expect_failures = [var.keycloak_realm]
}
