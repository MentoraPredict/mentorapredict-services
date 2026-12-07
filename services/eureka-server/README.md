# eureka-server

Service registry of the platform (module A), built on Spring Cloud Netflix Eureka. It is infrastructure, not one of the business microservices: it has no domain, database or API contract of its own.

**State:** base server only. No service registers in it yet, and it has **no authentication**: it must stay reachable only from the local machine or a private network, without real data. Registration and discovery are tracked in MPC-300. It does not encrypt traffic between services or authorize them.

## Run it

With Docker, from the repository root (the first start builds the image):

```bash
docker compose --profile eureka up -d --wait eureka-server
docker compose --profile eureka stop eureka-server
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

## Configuration

| Variable | Default | Use |
| --- | --- | --- |
| `EUREKA_HOSTNAME` | `localhost` | Name the server gives itself |
| `EUREKA_PORT` | `8761` | Host port in `compose.yml` only |

It runs as a single instance that neither registers with itself nor copies another one. The registry is kept in memory: after a restart, clients have to register again.

## Versions

The version of Spring Cloud is `spring-cloud` in [`gradle/libs.versions.toml`](../../gradle/libs.versions.toml). Each release train supports specific Spring Boot versions: change both together.

## Tests

```bash
./gradlew :services:eureka-server:build
```

`RegistroApiTest` starts the server and checks its readiness and its registry API. `ArquitecturaHexagonalTest` rejects packages outside the four layers if code is added.
