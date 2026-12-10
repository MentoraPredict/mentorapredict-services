# Creating a new service

The list of services and their modules is in the [services index](README.md).

There is no template service: each team decides how it builds its services. [`identity-service`](identity-service/README.md) is a complete example to read: hexagonal layout, OpenAPI contract, Flyway migrations, ArchUnit rules and unit and integration tests.

What does apply to every folder under `services/`, however you create it:

- **Rule H4:** a service depends only on `libs/*`, never on another service. Gradle enforces it.
- **The `mentora.servicio` plugin** gives Java 21, Spring Boot and the quality tools described in the [root README](../README.md#build-conventions). Applying it is what makes the build the same in every service.
- **This repository is public:** no secrets, AWS account IDs or real data.

## Steps

You need JDK 21. Run the commands in **Git Bash** (or any Unix shell) from the root of the repository. `SVC` is the short name of your service: lowercase letters only, because it is also a Java package. The example uses `catalog`.

### 1. Create the folder

The minimum is `services/catalog-service/build.gradle.kts` with `plugins { id("mentora.servicio") }`. There is no need to edit `settings.gradle.kts`: a folder with a `build.gradle.kts` is included automatically.

Create the layers under `src/main/java/ec/edu/mentora/<svc>/` as the [service layout](../README.md#service-layout-and-architecture-tests) describes, and add `ArquitecturaHexagonalTest`: the architecture rules only check a service that includes it.

### 2. Write its API contract

Add `libs/contracts/openapi/<svc>-service.yaml`, apply `id("mentora.openapi")` in the `build.gradle.kts` and configure `openApiGenerate` as `identity-service` does. The build generates the interfaces your controllers implement. See the [contracts README](../libs/contracts/README.md). Add the event schema to `libs/contracts/avro` when your service publishes events.

### 3. Create its local database

Each service owns its database. Two services must not share one: each has its own migrations and Flyway would find the history of the other. `compose.yml` creates only the database `mentora`, so create yours once, with the containers running:

```bash
SVC=catalog
docker compose up -d
docker exec mentora-postgres psql -U mentora -d mentora -c "CREATE DATABASE $SVC"
docker exec mentora-postgres psql -U mentora -d $SVC \
  -c "GRANT USAGE, CREATE ON SCHEMA public TO svc_migrator" -c "GRANT USAGE ON SCHEMA public TO svc_app"
```

If you changed `POSTGRES_USER` in `.env`, use that user instead of `mentora`. The roles come from `infra/local/sample-postgres/01-roles.sql`; if `svc_app` does not exist, see [Database migrations](../README.md#database-migrations). `docker compose down -v` deletes the local data.

Then start the service and open `http://localhost:8080/actuator/health` (add `--server.port=8081` inside `--args` if the port is taken):

```bash
./gradlew :services:$SVC-service:bootRun --args="--spring.profiles.active=dev"
```

### 4. Check that it builds

```bash
./gradlew :services:$SVC-service:spotlessApply :services:$SVC-service:build
./gradlew :services:$SVC-service:integrationTest     # needs Docker
```

Build after each step you take, so that a later failure comes from your last change.

## Tests

| Type | What it checks | Where | Class name |
| --- | --- | --- | --- |
| Unit | Domain and use cases, without Spring or a database | `src/test` | `*Test` |
| Component | The service wiring through HTTP, without a database | `src/test` | `*Test` |
| Architecture | Layer rules | `src/test` | `ArquitecturaHexagonalTest` |
| Integration | Real PostgreSQL and Kafka with Testcontainers | `src/integrationTest` | `*IT` |

```bash
./gradlew :services:<svc>-service:test                              # unit, component and architecture
./gradlew :services:<svc>-service:test --tests '*MyClassTest'       # one class
./gradlew :services:<svc>-service:integrationTest                   # integration, needs Docker
./gradlew build                                                     # everything that does not need Docker
```

- Tests use JUnit 5 and AssertJ; Mockito comes with them if you need test doubles.
- `src/test/resources/config/application.yml` starts the component tests **without a database**. When your use cases need a repository there, give the test a double of the output port.
- Integration tests start the whole service with the restricted database role; `identity-service` shows how.
- JaCoCo reports are written to `build/reports/jacoco/` after the tests.
- Checkstyle also checks the tests.

## Common problems

| Problem | What to do |
| --- | --- |
| `PKIX path building failed` when downloading on Windows | Your network or antivirus uses its own certificate. Add `systemProp.javax.net.ssl.trustStoreType=WINDOWS-ROOT` to **your** `~/.gradle/gradle.properties`, never to the file of the repository |
| The editor does not find `...interfaces.rest...` | Those classes are generated by the build. Build once, then run "Java: Clean Java Language Server Workspace" in VS Code |
| `UnsupportedClassVersionError` with `java -jar` | Your `java` is older than 21. `./gradlew bootRun` always uses JDK 21 |
| `password authentication failed for user "svc_app"` | The local database was created before the roles. Recreate it with `docker compose down -v` (deletes local data) |
