output "rest_api_id" { value = module.gateway.rest_api_id }
output "stage_arn" { value = module.gateway.stage_arn }
output "invoke_url" { value = module.gateway.invoke_url }
output "vpc_link_id" { value = module.gateway.vpc_link_id }
output "vpc_link_security_group_id" { value = module.gateway.vpc_link_security_group_id }
output "origin" { value = module.gateway.origin }
output "public_url" { value = module.gateway.public_url }
# Address of Keycloak as browsers reach it: KC_HOSTNAME and IDN_KEYCLOAK_PUBLIC_URL.
output "keycloak_url" { value = var.keycloak_realm == null ? null : "${module.gateway.public_url}/auth" }
