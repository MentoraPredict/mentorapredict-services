output "rest_api_id" { value = aws_api_gateway_rest_api.this.id }
output "stage_arn" { value = aws_api_gateway_stage.this.arn }
output "invoke_url" { value = aws_api_gateway_stage.this.invoke_url }
output "vpc_link_id" { value = aws_apigatewayv2_vpc_link.this.id }
output "vpc_link_security_group_id" { value = aws_security_group.vpc_link.id }
output "origin" { value = local.origin }
# Built from the identifier of the API and not from the stage, so it is known before the stage.
output "public_url" { value = "${local.origin}/${var.stage_name}" }
