# eureka-server

Service registry of the platform (module A), built on Spring Cloud Netflix Eureka. It is infrastructure, not one of the business microservices: it has no domain, database or API contract of its own.

**State:** the services can register in it, but no call uses the registry yet to find another service. It has **no authentication**: it must stay reachable only from the local machine or a private network, without real data. Registration is tracked in MPC-300, and finding each other through the registry in MPC-739. It does not encrypt traffic between services or authorize them.

## Run it

With Docker, from the repository root (the first start builds the image):

```bash
docker compose up -d --wait eureka-server
docker compose stop eureka-server
```

Without Docker (JDK 21):

```bash
./gradlew :services:eureka-server:bootRun
```

| Address | What it is |
| --- | --- |
| <http://localhost:8761> | Dashboard |
| <http://localhost:8761/eureka/apps> | Registry API |
| <http://localhost:8761/actuator/health/readiness> | Health check used by Compose and the platform |

## Registration of the services

Every service gets the Eureka client from [`libs/discovery`](../../libs/discovery), through the `mentora.servicio` convention, so a new service needs no configuration of its own. Registration is on by default; a service without a registry keeps working and retries:

| Variable | Default | Use |
| --- | --- | --- |
| `EUREKA_ENABLED` | `true` | `false` turns registration off; the tests run like that |
| `EUREKA_URL` | `http://localhost:8761/eureka/` | Registry API; `compose.yml` sets the name of the container |

A service registers with its private IP address and the name in `spring.application.name`. With Docker:

```powershell
docker compose up -d --build identity-service
```

The registry lists it at <http://localhost:8761>. In AWS, `deploy-environment.py` sets both variables on identity, tenant and audit once the brokers layer exists.

## Configuration

| Variable | Default | Use |
| --- | --- | --- |
| `EUREKA_HOSTNAME` | `localhost` | Name the server gives itself |
| `EUREKA_PORT` | `8761` | Host port in `compose.yml` only |

The server runs as a single instance that neither registers with itself nor copies another one. The registry is kept in memory: after a restart, clients have to register again.

## Versions

The version of Spring Cloud is `spring-cloud` in [`gradle/libs.versions.toml`](../../gradle/libs.versions.toml). Each release train supports specific Spring Boot versions: change both together.

## Tests

```bash
./gradlew :services:eureka-server:build
```

`RegistroApiTest` starts the server and checks its readiness and its registry API. `ArquitecturaHexagonalTest` rejects packages outside the four layers if code is added.
