run "qa_catalog" {
  command = plan

  assert {
    condition     = toset(keys(output.services)) == toset(["PEO", "ACA"])
    error_message = "Only PEO and ACA belong to this QA inventory."
  }
  assert {
    condition = alltrue([for service in values(output.services) :
      service.port == 8080 && service.health_check_path == "/actuator/health/readiness" && service.health_grace_seconds == 120
    ])
    error_message = "Both services use the HTTP readiness probe and a 120-second startup allowance."
  }
  assert {
    condition     = output.services.ACA.environment.SPRING_FLYWAY_LOCATIONS == "classpath:db/aca-fresh,classpath:db/aca-common" && !output.services.ACA.public_facade
    error_message = "A fresh ACA database needs its independent-role migrations and no public facade."
  }
  assert {
    condition     = output.services.PEO.environment.PEO_ACADEMIA_GRPC_ENABLED == "false" && output.services.PEO.environment.PEO_EVENTS_RELAY_ENABLED == "false"
    error_message = "Unapproved integration paths remain disabled."
  }
}
