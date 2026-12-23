mock_provider "aws" {}

variables {
  name       = "mp-stg-use1"
  vpc_id     = "vpc-0123456789abcdef0"
  subnet_ids = ["subnet-0123456789abcdef0", "subnet-0123456789abcdef1"]
  allowed_source_security_groups = {
    bastion = "sg-0123456789abcdef0"
  }
  services = {
    sample = { port = 80, path_patterns = ["/*"], priority = 10 }
  }
}

run "private_alb" {
  command = plan
  assert {
    condition     = aws_lb.this.internal && aws_lb_target_group.service["sample"].target_type == "ip" && aws_lb_target_group.service["sample"].health_check[0].path == "/actuator/health/readiness"
    error_message = "The ALB must be internal and target Fargate IP addresses with a health check."
  }
  assert {
    condition     = aws_vpc_security_group_ingress_rule.source["bastion"].referenced_security_group_id == "sg-0123456789abcdef0" && aws_lb_listener_rule.service["sample"].priority == 10
    error_message = "The listener must route requests and accept only configured security groups."
  }
}

run "no_access_logs_without_a_bucket" {
  command = plan
  assert {
    condition     = aws_lb.this.access_logs[0].enabled == false
    error_message = "Without a bucket the access logs stay off."
  }
}

run "access_logs" {
  command = plan
  variables {
    access_logs_bucket = "mp-stg-alb-logs"
  }
  assert {
    condition     = aws_lb.this.access_logs[0].enabled && aws_lb.this.access_logs[0].bucket == "mp-stg-alb-logs"
    error_message = "The ALB must write its access logs to the given bucket."
  }
}

run "reject_duplicate_priorities" {
  command = plan
  variables {
    services = {
      first  = { port = 80, path_patterns = ["/first/*"], priority = 10 }
      second = { port = 80, path_patterns = ["/second/*"], priority = 10 }
    }
  }
  expect_failures = [var.services]
}
