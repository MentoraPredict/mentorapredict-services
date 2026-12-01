# official-document-service (DOC)

## Responsibility

Official Module B enrollment attestations and certificates.

FIL handles file storage and scanning. Report card ownership across DOC, GRD and RPT remains under review.

## Status and architecture

This Module B service is an executable technical skeleton. Its Spring Boot entry point is the composition root. The `domain`, `application`, `application/port/in`, `application/port/out`, `infrastructure` and `interfaces` packages follow hexagonal architecture. Business implementation is pending.

`mentora.servicio` supplies Java 21, Spring Boot dependency management, JUnit and the shared quality configuration. The architecture test uses `libs/arch-rules`. Shared platform and testing components can be introduced when a service uses them. Service dependencies do not include other microservices.

## Build and run

Install JDK 21 and run these commands from the repository root in PowerShell.

```powershell
.\gradlew.bat :services:official-document-service:build
.\gradlew.bat :services:official-document-service:test
.\gradlew.bat :services:official-document-service:bootRun
```

The default port is 8080. To choose another port, pass `--args="--server.port=8081"` to `bootRun`.

## Health checks

The operational endpoints are `/actuator/health`, `/actuator/health/liveness` and `/actuator/health/readiness`.

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
Invoke-RestMethod http://localhost:8080/actuator/health/liveness
Invoke-RestMethod http://localhost:8080/actuator/health/readiness
```

## Contracts and future work

This skeleton publishes and consumes no events. Its business API, internal gRPC contracts and versioned Avro events require design and review in `libs/contracts`. Persistence, authorization, business workflows and transactional messaging are future service work. Event topics and consumers remain subject to the Module B catalog reconciliation, as do global criticality and the DOC/GRD/RPT boundary. See the [Module B catalog](../module-b-catalog-proposal.md).
