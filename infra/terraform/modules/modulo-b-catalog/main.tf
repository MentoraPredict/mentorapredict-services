terraform {
  required_version = ">= 1.10.0, < 2.0.0"
}

# Inventory only: deployment layers must supply images, secrets and existing infrastructure.
locals {
  services = {
    PEO = {
      name                 = "people-service"
      level                = 1
      port                 = 8080
      database_name        = "people"
      database_app_role    = "peo_app"
      database_owner_role  = "peo_migrator"
      health_check_path    = "/actuator/health/readiness"
      liveness_path        = "/actuator/health/liveness"
      health_grace_seconds = 120
      public_facade        = true
      dependencies         = ["postgresql", "oidc-jwks"]
      environment = {
        SPRING_PROFILES_ACTIVE    = "qa"
        PEO_EVENTS_RELAY_ENABLED  = "false"
        PEO_ACADEMIA_GRPC_ENABLED = "false"
        PEO_ACADEMIA_REST_ENABLED = "false"
      }
      required_environment = ["DB_URL", "DB_USER", "DB_PASSWORD", "DB_MIGRATION_USER", "DB_MIGRATION_PASSWORD", "OIDC_ISSUER_URI", "OIDC_JWK_SET_URI", "MENTORA_API_AUDIENCE"]
    }
    ACA = {
      name                 = "academic-service"
      level                = 1
      port                 = 8080
      database_name        = "academic"
      database_app_role    = "aca_app"
      database_owner_role  = "aca_migrator"
      health_check_path    = "/actuator/health/readiness"
      liveness_path        = "/actuator/health/liveness"
      health_grace_seconds = 120
      public_facade        = false
      dependencies         = ["postgresql"]
      environment = {
        SPRING_PROFILES_ACTIVE   = "qa"
        SPRING_FLYWAY_LOCATIONS  = "classpath:db/aca-fresh,classpath:db/aca-common"
        ACA_EVENTS_RELAY_ENABLED = "false"
        ACA_GRPC_ENABLED         = "false"
      }
      required_environment = ["DB_URL", "DB_USER", "DB_PASSWORD", "DB_MIGRATION_USER", "DB_MIGRATION_PASSWORD"]
    }
  }
}

output "services" {
  description = "QA inventory for the two implemented Module B services; no AWS resources are created."
  value       = local.services
}
