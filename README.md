# MentoraPredict

MentoraPredict is a school management platform for Ecuadorian schools (basic and high school education) built around a virtual classroom. It connects what happens in class with grades, attendance, family communication and student welfare, and uses those signals to warn teachers and counselors about students at risk of dropping out, before it happens.

This repository, **mentorapredict-services**, holds the server side of the platform: the microservices, the shared contracts, the risk inference code and the infrastructure as code. The client applications live in [`mentorapredict-clients`](https://github.com/MentoraPredict/mentorapredict-clients).

> MentoraPredict is an academic project of the Universidad Central del Ecuador (Distributed Programming course). It is not launched as a commercial product.

## Overview

MentoraPredict puts the daily work of teachers and students in one place. Teachers publish materials, assignments and quizzes; students hand in work and read feedback; families follow progress; and the institution closes academic periods, issues official report cards and follows the rules of the Ministry of Education by configuration.

The platform is modular: each institution activates only the modules it needs (enrollment, grading, attendance, communication, student welfare, early warning, analytics, tuition, coexistence, technical high school, and more). The virtual classroom is the core, and everything else connects to it.

## Problem Statement

In Ecuadorian schools, dropout and low performance are rarely sudden. They are a process whose signals already exist inside the institution, but scattered: accumulated absences, falling grades, behavior changes, late tuition payments and family context known by the counseling team. When someone puts these signals together, the student has usually stopped attending.

School management is fragmented:

- Grades live in spreadsheets or notebooks, and report cards are built by hand.
- Attendance is found late, so the regulatory absence threshold is crossed without warning.
- Families are contacted through personal messaging groups, with no traceability and with exposure of minors' data.
- Counseling files are kept on paper, without systematic follow-up or alerts.
- Assignments and materials are spread across messaging groups, email and external classrooms, and none of that reaches grades, families or alerts.
- Regulation changes are noticed late, and handling minors' data without controls is costly under the Ecuadorian data protection law (LOPDP).

## System Objective

Digitalize the full academic cycle of an institution and use its data to detect academic risk early. In short:

1. Digitalize enrollment, grading, attendance and official documents in each institution.
2. Apply the rules of the Ministry of Education by configuration, so report cards are never issued with an outdated calculation rule.
3. Detect risk of dropout or low performance early enough to intervene, with explainable alerts that a person reviews.
4. Protect the data of minors: access is controlled by role and every access to personal data is audited.
5. Work for institutions with limited connectivity: essential operations can be completed offline.
6. Make the virtual classroom the daily workplace, with its results connected to grades, notices and early warning.
7. Keep the product up to date with regulation, always with a human decision.

## Architecture Overview

The server side has a global baseline of **29 microservices** (Java 21 and Spring Boot) organized as a Gradle multiproject monorepo. The Module B owner has approved a target catalog of 32 (12 A, 10 B, 10 C), pending reconciliation with the global architecture. The services are split into three work modules (A, B and C) that are developed separately and integrate only through events and asynchronous commands. See the [Module B catalog review](services/module-b-catalog-proposal.md).

- **Service design:** hexagonal structure (`domain`, `application`, `infrastructure`, `interfaces`), verified with ArchUnit. A service depends only on `libs/*`, never on another service.
- **Communication:** each module exposes one REST facade (`tenant-service`, `people-service` and `classroom-service`) and talks to its own services with gRPC. Between modules there are no synchronous calls: only Kafka, RabbitMQ and MQTT messages.
- **Contracts:** OpenAPI, Avro and gRPC definitions live in `libs/contracts`. The clients generate their types from the same files.
- **Data:** PostgreSQL with multi-tenancy by institution (row level security). Each database cluster serves services of a single module.
- **Identity:** Keycloak (OIDC and OAuth 2) with optional federation to each institution's identity system or Active Directory.
- **Delivery:** Terraform for infrastructure and ECS/Fargate for the initial runtime, with the shared internal ALB and ECS task roles; EKS/Helm/IRSA is a later phase. Observability uses OpenTelemetry, with the module as a label on every metric, log and trace.
- **Machine learning:** the risk inference service and the data analysis code are written in Python and live in `ml/`.

## Core Platform Capabilities

| Capability | What it does |
| --- | --- |
| Virtual classroom (core) | Classrooms per subject, section and period; units and content; assignments with feedback; quizzes; announcements; activity signals for early warning |
| Institutional core | Institutions, users and roles, people and guardians, academic structure, schedules and audit trail |
| Enrollment | Admission, quotas and enrollment |
| Grading and promotion | Grades, averages, period closing, report cards, certificates and promotion rules |
| Attendance | Per-class records, justifications and absence thresholds |
| Early warning | Academic and behavioral risk, kept separate, with alerts that explain their reasons and are reviewed by a person |
| Communication | Notices, scheduled summons to guardians with confirmation, reminders and contact preferences |
| Student welfare | Counseling cases, automatic referrals and confidential follow-up |
| Coexistence | Behavior code of each institution, due process, sanctions and educative measures, kept apart from academic performance |
| Analytics and reports | Dashboards, official reports and exports |
| Tuition and finance | Charges, late payments and reconciliation with payment gateways |
| Integrations and identity | Ministry of Education and tax integrations, messaging providers, federated login and Active Directory |
| Regulation watch | Internal tool that follows regulation changes and proposes adjustments for a person to decide |
| Technical high school | Project-based learning, training modules, practices and competency assessment for technical specialties |

## Vision

A school where the information that already exists stops being scattered. Teachers work in a classroom that feeds grades, notices and alerts by itself. Families know what happens, when it happens. Counselors receive the right signals, with the reasons behind them, while there is still time to help. And the institution complies with the rules by default, protecting the data of minors.

The prediction supports people, it never replaces them: every alert is explainable and reviewed by a person before any action is taken.

---

# Repository

## Structure

```text
mentorapredict-services/
├── settings.gradle.kts        includes every subproject
├── gradle/libs.versions.toml  single version catalog
├── build-logic/               Gradle convention plugins (mentora.calidad, mentora.servicio, mentora.biblioteca, mentora.openapi)
├── config/checkstyle/         shared Checkstyle rules
├── libs/
│   ├── contracts/             OpenAPI, Avro and gRPC (contracts between services)
│   ├── arch-rules/            ArchUnit rules of the hexagonal architecture (H1 to H10)
│   ├── platform/              shared technical code: UUID v7, clock, domain errors, outbox, inbox, correlation and tenant context
│   └── testing/               test doubles: fixed clock, sequential identifiers, in-memory outbox and inbox
├── services/<svc>-service/    one Gradle subproject per service (29)
├── ml/                        risk inference and data analysis (Python)
├── extensions/keycloak-spi/   Keycloak extensions
├── infra/                     Terraform (QA and production)
└── gitops/                    manifests read by Argo CD
```

Rules:

- A service can only depend on `libs/*`, never on another service.
- Every folder under `services/` or `libs/` that has a `build.gradle.kts` becomes a Gradle subproject automatically; there is no need to edit `settings.gradle.kts`.
- Do not commit secrets, AWS account IDs or real data: **this repository is public**. Secrets live in AWS Secrets Manager.

### Service layout and architecture tests

The [services index](services/README.md) describes every service. To create one, follow [Creating a new service](services/CREATING-A-SERVICE.md).

Every service uses this hexagonal layout under `ec.edu.mentora.<svc>`; `services/identity-service` follows it. Create the folders by hand or in your IDE, as long as the layout below is respected:

```text
ec.edu.mentora.<svc>/
├── Application, config     Spring entry point and composition of beans (the only place that knows adapters and use cases)
├── domain/                 entities, value objects, domain services, domain events and errors (no framework)
├── application/            use cases
│   └── port/
│       ├── in/             input ports: use case interfaces and their commands
│       └── out/            output ports: what the service needs from the outside
├── infrastructure/         output adapters: repositories, Kafka, HTTP clients, cache
│   └── outbox/             transactional outbox and its relay
└── interfaces/             input adapters: REST controllers, request and response objects, error translation
    └── events/             event consumers
```

A request goes `interfaces` (controller) → `application.port.in` (use case) → `domain`, and the use case reaches the outside through `application.port.out`, implemented in `infrastructure`. The domain and the use cases carry no Spring annotations; they are wired in the composition root.

NullAway checks a package when it has a `package-info.java` with `@NullMarked` or when the module lists it in `mentora.nullaway.annotatedPackages` (identity-service does, so it has no `package-info.java` files). Nothing else may live under the root package: `util` or `common` packages are rejected.

The rules of DOC-CAL-08 section 3 are ArchUnit tests that live in `libs/arch-rules` and run with `./gradlew build`. A violation fails the build.

| Rule | What it forbids |
| --- | --- |
| H1 | `domain` importing other layers or any framework: Spring, Jakarta (persistence, validation, annotations), Jackson, Hibernate, jOOQ, cloud SDKs or Kafka |
| H2 | `application` importing `infrastructure` or `interfaces` |
| H3 | `infrastructure` and `interfaces` importing each other |
| H4 | a service depending on another service; only `libs/*` and the generated contracts are allowed |
| H5 | a shared library containing the business logic of a service |
| H6 | SQL or database access outside `infrastructure` |
| H7 | a repository that accesses SQL without resolving `tenant_id` through `TenantContext` |
| H8 | cycles between the layers |
| H9 | `domain` or `application` publishing directly to Kafka or depending on the outbox adapter instead of an output port |
| H10 | `domain` reading the clock or random sources directly (`Instant.now()`, `UUID.randomUUID()`, `Math.random()`, `System.currentTimeMillis()` and similar); inject a `Clock` or an identifier source instead |
| Layout | any package under the service root other than the four layers |

All ten rules run as ArchUnit tests, so any violation fails the build. The allowed exception is an output adapter: it may use SQL, `TenantContext` and the outbox because it lives in `infrastructure`.

The rules only check a service that includes the test below: a service that does not add it is not verified. Add it to every new service:

```kotlin
// services/<svc>-service/build.gradle.kts
dependencies {
    testImplementation(project(":libs:arch-rules"))
}
```

```java
@AnalyzeClasses(
    packages = "ec.edu.mentora.<svc>",
    importOptions = ImportOption.DoNotIncludeTests.class)
class ArquitecturaHexagonalTest {
  @ArchTest static final ArchTests hexagonal = ArchTests.in(HexagonalRules.class);
}
```

`libs/arch-rules` has its own tests with deliberately broken fixtures, so each rule is proven to fail when it should.

## Starting an environment

| Guide | Use |
| --- | --- |
| [Local: test before AWS](infra/guides/local-first-start.md) | Try the platform base of module A on your machine, step by step |
| [QA: first start of a laboratory](infra/guides/qa-first-start.md) | Bring up an empty or reset Learner Lab, in order, with a check for each step |
| [Production: first start](infra/guides/production-first-start.md) | What changes from QA and the order of the first start; production cannot be started yet |

## Module C QA infrastructure

The Module C data layer is added on top of the Module A QA infrastructure without modifying it. It lives in [`infra/terraform/compositions/80-modulo-c`](infra/terraform/compositions/80-modulo-c/README.md) and creates the shared PostgreSQL instance, Valkey, Secrets Manager entries, KMS keys, SSM parameters, the Kafka topic catalogue and, on a full account, one IRSA role per service. In the Learner Lab, `create_service_roles = false` reuses `LabRole` instead. Kafka is the single node of [`62-brokers`](infra/terraform/compositions/62-brokers/README.md), reached in plaintext on the internal NLB port 9092. The database and topic stages are in `81-modulo-c-databases` and `82-modulo-c-topics`. The Helm values that parameterize the Module A chart are in [`infra/helm/modulo-c`](infra/helm/modulo-c/README.md).

The apply order, the additional monthly cost and the security model are documented in the composition README. The modules and the composition have tests with mocked providers, so they can be planned without AWS credentials:

```bash
terraform -chdir=infra/terraform/modules/modulo-c-data test
terraform -chdir=infra/terraform/modules/modulo-c-service test
terraform -chdir=infra/terraform/modules/modulo-c-topics test
terraform -chdir=infra/terraform/compositions/80-modulo-c test
```

## Requirements

| Tool | Used for |
| --- | --- |
| Git | Cloning and working with branches |
| JDK 21 | Building and running the services (set `JAVA_HOME` to it) |
| Gradle | Comes with the wrapper (`./gradlew`); no installation needed |
| Docker | Local environment with Docker Compose (development only) |
| Python 3.12 or later and `uv` | `ml/` only |

## Getting started

```bash
git clone https://github.com/MentoraPredict/mentorapredict-services.git
cd mentorapredict-services
git checkout dev
```

Check the setup with `./gradlew build`. Work branches start from `dev`. Before opening your first pull request, read the [contributing guide](CONTRIBUTING.md).

## Local environment

`compose.yml` starts the infrastructure a service needs on your machine: PostgreSQL 17, Kafka (single node, KRaft), [Eureka](#eureka) and, when you ask for them, [RabbitMQ](#rabbitmq) and [Keycloak](#keycloak). You need Docker running. The group is named `mentora-local` and its shared containers `mentora-postgres`, `mentora-kafka` and `mentora-rabbitmq`, so you do not need `-p` or any other option: `docker compose up -d` is enough.

```bash
docker compose up -d                          # PostgreSQL on localhost:5432 and Kafka on localhost:9092
./gradlew :services:<svc>-service:bootRun --args="--spring.profiles.active=dev"
docker compose down                           # stop them (add -v to delete the data too)
```

A service that uses the database needs it to start, so run it with the `dev` profile (see below). The values in `compose.yml` are for local development only and are not secrets (administrator, password and database are all `mentora`; the roles of the service are in [Database migrations](#database-migrations)). To change a port or a value, copy `.env.example` to `.env`; `.env` is ignored by git. Never commit real passwords: **this repository is public**.

### Kafka

Kafka starts with `docker compose up -d`. To start only the broker, wait until it is healthy and list its topics:

```bash
docker compose up -d --wait kafka
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
```

An empty list is normal on a new broker. It has no authentication and is for local development only.

### RabbitMQ

RabbitMQ is optional: it has the `rabbitmq` Compose profile and its own volume. Only identity-service uses it, for its
[invitation notices](services/identity-service/README.md#invitation-notices), which are off by default.

```bash
docker compose --profile rabbitmq up -d --wait rabbitmq
docker compose --profile rabbitmq exec rabbitmq rabbitmq-diagnostics -q check_port_connectivity
docker compose --profile rabbitmq stop rabbitmq
```

AMQP listens on `localhost:5672` and the management interface on <http://localhost:15672>, both reachable only from your machine. The user and password are `mentora` unless your `.env` says otherwise, and are applied only when the data volume is new. Users per module, permissions, exchanges and queues are not configured yet.

### Eureka

The service registry is [`eureka-server`](services/eureka-server/README.md). It starts with the services, which register in it; `EUREKA_ENABLED=false` turns registration off. The first start builds its image, which downloads Gradle and the dependencies.

```bash
docker compose up -d --wait eureka-server
docker compose stop eureka-server
```

The dashboard is on <http://localhost:8761>, reachable only from your machine. It has no authentication.

### Keycloak

Keycloak is optional: it has the `keycloak` Compose profile, its own PostgreSQL and its own volume. Before the first start, copy `.env.example` to `.env` (if you do not have one yet) and set `KEYCLOAK_DB_PASSWORD` and `KEYCLOAK_ADMIN_PASSWORD` to values of your own. They have no default.

```bash
docker compose --profile keycloak up -d keycloak     # admin console on http://localhost:8180
docker compose --profile keycloak ps                 # wait until keycloak is "healthy"
docker compose --profile keycloak stop keycloak keycloak-postgres
```

The passwords are applied only when the database is new: changing them in `.env` later does not change them. To start again from an empty Keycloak, which deletes all its local data:

```bash
docker compose --profile keycloak rm -sf keycloak keycloak-postgres
docker volume rm mentora-local_keycloak-postgres-data
```

This setup runs `start-dev` over plain HTTP and is for local development only. It is not the QA deployment.

#### Realm `mentora`

On start, Keycloak creates the realm from [`infra/local/keycloak/mentora-realm.json`](infra/local/keycloak/mentora-realm.json). It follows the [token contract](libs/contracts/identity-tenant-proposal.md) and the [role catalogue](libs/contracts/identity/roles-v1.md). Both are still proposals, so treat the realm as provisional.

| Item | Configuration |
| --- | --- |
| Tokens | RS256, access tokens last 5 minutes. Refresh tokens work once: using one again ends the session |
| Roles | The 13 base codes of the catalogue, as realm roles. `CUSTOM:<uuid>` roles are not configured |
| `mentora-web` | Public client with PKCE. Local redirect `http://localhost:5173/*` is a placeholder until the web application defines its own |
| `mentora-mobile` | Public client with PKCE for the mobile application, with the same claims as `mentora-web`. Redirects: `mentorapredict://*` (installed application) and `exp://127.0.0.1:8082/*` (Expo Go on port 8082) |
| `identity-service` | Confidential client, with `manage-users` of `realm-management` for its service account and the authorization code flow with PKCE for the [sign-in with Keycloak](services/identity-service/README.md#sign-in-with-keycloak). Keycloak generates its secret on import: read it in the admin console and never commit it |
| `aud` | `mentora-api` |
| `roles` | Only catalogue roles; the token has no `realm_access`, name or email |
| `tid` | Taken from the user attribute `tid`, which only administrators can see or edit. One value per user: choosing between institutions is not designed yet |
| `idp` | Always `propio`. **It must change before adding any federated sign-in** (Active Directory or another provider) |

Two limits to keep in mind:

- `manage-users` lets `identity-service` assign **any** realm role, including `PLT_ADMIN`. The realm does not restrict this. Agreed, and **not implemented yet**: when role assignment is built, `identity-service` must reject the platform roles (`PLT_*`). The realm of QA and production (`infra/keycloak`) has no `PLT_*` roles and this client cannot create one, so there is nothing to assign even if its secret leaks (checked locally).
- Clients that call the Keycloak Admin API need the `kc-admin-api` client scope (Keycloak 26.8.2 or later). The file already assigns it to `identity-service`.

The realm file has no users, passwords or client secrets, apart from the entry that gives the `identity-service` service account its role. Keep it that way.

**Checking sign-in and tokens:** with Keycloak healthy, run this from the repository root. It needs Python 3.12 or later and no extra packages:

```bash
python -m unittest discover -s infra/local/keycloak-check -v
```

It signs in through the real login page with `mentora-web` and `mentora-mobile`, both with PKCE, checks the signature and the claims of the access token, checks that wrong or reused credentials and codes are rejected, and checks that a user cannot read or change their own `tid`. It creates fictitious users with random passwords and deletes them at the end. It uses the administrator of your `.env`, never prints passwords or tokens, and only talks to this machine. It is not part of `./gradlew build` or of CI, and it does not test QA.

**Reaching it from a phone:** Keycloak and `identity-service` are used as `localhost`, which is the
issuer of the tokens, and `exp://127.0.0.1:8082` is only accepted from the same address. An Android
phone connected by USB, or an emulator, reaches this machine that way after forwarding the ports,
with Expo started with `--localhost`:

```bash
adb reverse tcp:8082 tcp:8082   # Expo
adb reverse tcp:8180 tcp:8180   # Keycloak
adb reverse tcp:8081 tcp:8081   # identity-service
```

Over Wi-Fi the address is another one and the sign-in is refused.

The sign-in was completed on 2026-12-04 from an Android phone connected by USB, with Expo Go 58. It
needs an application that asks to come back to the `exp://` address in Expo Go
(`mentorapredict-clients`, MPC-667): Expo Go cannot open `mentorapredict://`. Close Expo Go
completely before opening the project again; a second opening in the same session may fail with
`Cannot find native module`. An emulator has not been tried.

**Changing the file:** Keycloak skips the import when the realm already exists. To apply a change, delete the `mentora` realm in the admin console, which deletes its users and its generated secret, and run `docker compose --profile keycloak restart keycloak`.

### Integration tests with Testcontainers

Unit and component tests run with `./gradlew build` and do not need Docker. Tests that need a real database or broker live in `src/integrationTest` of the service and run with:

```bash
./gradlew integrationTest
```

[Testcontainers](https://testcontainers.com) starts a throwaway PostgreSQL and Kafka from the test itself, on random ports, and removes them when it finishes. There is nothing to configure and they do not clash with the containers of `compose.yml`: Kafka uses `@ServiceConnection`, and PostgreSQL gets the same roles as `compose.yml`, so the tests run with the restricted role of the service. The `mentora.servicio` plugin sets up the `integrationTest` source set and the Testcontainers dependencies; `services/identity-service` shows how to use them (`IdentityIntegrationTest`, `IdentityPostgresInitializer` and the `*IT` classes). They are not part of `./gradlew build` on purpose, so a clone with only JDK 21 still builds. The CI pipeline will need to run `integrationTest` too (the G1 gate is a separate task).

### Module C local environment

Module C extends this environment with the ten Module C services and the dependencies Module A does not provide. It uses the `modulo-c` profile in [`compose.modulo-c.yml`](compose.modulo-c.yml), so `compose.yml` is not modified. The details are in [`infra/local/modulo-c/README.md`](infra/local/modulo-c/README.md).

```bash
make up-c      # build and start the ten services and their dependencies
make ps        # show the containers and their health
make seed      # apply the seeds (safe to run more than once)
make logs      # follow the logs
make down      # stop and remove the containers
```

Without `make`, use `docker compose -f compose.yml -f compose.modulo-c.yml --profile modulo-c` with the same arguments.

| Service | Host port | Local dependencies |
| --- | ---: | --- |
| `classroom-service` | 8090 | PostgreSQL, Kafka, Valkey |
| `content-service` | 8091 | PostgreSQL, Kafka, Valkey, S3, antivirus stub |
| `assignment-service` | 8092 | PostgreSQL, Kafka, S3, antivirus stub |
| `quiz-service` | 8093 | PostgreSQL, Kafka |
| `grading-service` | 8094 | PostgreSQL, Kafka |
| `attendance-service` | 8095 | PostgreSQL, Kafka, antivirus stub |
| `attendance-compliance-service` | 8096 | PostgreSQL, Kafka |
| `analytics-service` | 8097 | PostgreSQL, Kafka, S3 |
| `reporting-service` | 8098 | PostgreSQL, Kafka, S3 |
| `risk-service` | 8099 | PostgreSQL, Kafka |

The profile adds Valkey, LocalStack S3, an antivirus stub, a `db-init` job and a `seed` job. PostgreSQL and Kafka stay the Module A containers; the overlay only adds an internal Kafka listener (`kafka:29092`) for the containers and keeps `localhost:9092` for the host. Every long-running container has a healthcheck, and the startup order is explicit: PostgreSQL and Kafka must be healthy; `db-init` and `s3-init` run in parallel; `seed` waits for `db-init`; and each service waits for the jobs and dependencies it needs.

`make seed` creates the `modulo_c` database inside the Module A PostgreSQL instance and applies two Flyway migrations. The data is fictitious and deterministic: one institution, three classrooms, forty students and one teacher, with the students split 14 / 13 / 13. The Flyway history table and `ON CONFLICT DO NOTHING` make a second run a no-op.

The S3 credentials are the dummy values `test` / `test` that LocalStack accepts, and the database passwords are the local `svc_migrator` / `svc_app` values from Module A. There is no AWS account, no real password and no real student data. The antivirus stub always answers `clean`: never use it outside local development.

The ten services are still skeletons. The profile gives them a place to run and the dependencies they will use; their own migrations and endpoints come with their implementation stories.

## Configuration and health checks

`services/identity-service` shows how a service is configured. `src/main/resources/application.yml` holds what is common to all environments (including Java 21 virtual threads), and `application-dev.yml`, `application-qa.yml` and `application-prod.yml` add or replace values for each one. Choose the environment with the Spring profile, either with the `SPRING_PROFILES_ACTIVE` variable or like this:

```bash
./gradlew :services:<svc>-service:bootRun --args="--spring.profiles.active=dev"
```

No profile is active by default. **This repository is public**: never write passwords, tokens or AWS account IDs in these files; sensitive values come from environment variables, such as `${DB_PASSWORD}`.

[Spring Boot Actuator](https://docs.spring.io/spring-boot/reference/actuator/) provides the health checks (DOC-INF-03 section 5.4). They are routes for the platform, not part of the business API, so they have no `/v1` prefix:

| Route | Question it answers |
| --- | --- |
| `/actuator/health` | Is the service healthy? |
| `/actuator/health/liveness` | Is the process still working? It never checks the database or other services |
| `/actuator/health/readiness` | Can it receive traffic? Add here the dependencies the service cannot work without |

Only `health` and `info` are exposed over HTTP, and health shows no details. Keep it that way: other Actuator endpoints, such as `env` or `heapdump`, can reveal secrets or data.

## Database migrations

[Flyway](https://documentation.red-gate.com/flyway) applies the pending migrations when the service starts. It works the same on the local PostgreSQL and on RDS or Aurora PostgreSQL (not yet tested against them).

**Convention**

- Scripts live in `src/main/resources/db/migration` and are named `V<n>__descripcion.sql` (two underscores, `n` is the next number). A badly named script stops the startup.
- **Never edit a migration that was already applied** anywhere: add a new one. Flyway compares checksums and stops if one changed.
- During a deployment the old and the new version of the service run at the same time, so use **expand/contract**: first add what is new (compatible with the old code), then move the data and the code, and remove the old part in a later release. Never rename or drop a column in one step.
- There is no automatic undo: a problem is fixed with a new migration. Try it in QA first. `flyway clean` is disabled.
- The template does not include an outbox table.

**Every table with data of an institution** (rule H7, DOC-ARQ-06 section 5) has `tenant_id uuid NOT NULL`, includes it in its primary and foreign keys, enables **and forces** row-level security with a policy, and grants privileges to `svc_app`. Copy `V1__crear_tabla_muestra.sql`. `MigracionesIT` fails if a table is missing this protection. The service sets the institution in each transaction with `set_config('app.tenant_id', ?, true)`; without it no row is visible. The template has no shared institution context: each service implements this in its repositories.

**Two database roles**

| Role | Used by | Can |
| --- | --- | --- |
| `svc_migrator` | Flyway only | Create and change tables |
| `svc_app` | The running service | Read and write rows; it cannot skip row-level security |

Never run the service as a superuser or as a role with `BYPASSRLS`: row-level security would not protect anything.

| Variable | Meaning |
| --- | --- |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Connection of the service |
| `DB_MIGRATION_USER`, `DB_MIGRATION_PASSWORD` | Connection of Flyway |
| `DB_MIGRATION_URL` | Optional, `DB_URL` by default. Point it directly at the writer instance when the service goes through PgBouncer |

The `dev` profile has defaults that match `compose.yml`; `qa` and `prod` have none. Locally, the roles are created by `infra/local/sample-postgres/01-roles.sql` only when the database is new. **If you started the database before these roles existed**, recreate it once with `docker compose down -v` (this deletes your local data).

`./gradlew build` still works without Docker: those tests start the service without a database (`src/test/resources/config/application.yml`). The migrations and the isolation between institutions are tested by `./gradlew integrationTest`.

## Build conventions

Every service and library gets its build setup from a convention plugin in `build-logic/`, so a `build.gradle.kts` only says which kind of project it is:

```kotlin
// services/grading-service/build.gradle.kts
plugins {
    id("mentora.servicio")
}
```

| Plugin | Use it in | What it adds |
| --- | --- | --- |
| `mentora.servicio` | `services/<svc>-service` | `mentora.calidad`, the Spring Boot plugin and BOM (executable jar), `spring-boot-starter-test`, ArchUnit and the Testcontainers BOM |
| `mentora.openapi` | services with an HTTP API | Generates the server interfaces and DTOs from `libs/contracts/openapi/<service>.yaml`; the service only names its packages |
| `mentora.biblioteca` | `libs/*` | `mentora.calidad` and `java-library` (no Spring Boot executable, no business logic: rule H5), JUnit 5, AssertJ and ArchUnit |
| `mentora.calidad` | applied by the two above; do not use it directly | The shared Java and quality setup described below |

All versions come from `gradle/libs.versions.toml`; do not write a version in a `build.gradle.kts`.

### Quality tools

`mentora.calidad` runs these on every `./gradlew build`; any failure stops the build:

| Tool | What it checks |
| --- | --- |
| Java 21 toolchain | Compiles with JDK 21 whatever JDK runs Gradle |
| `javac` with `-Xlint:all -Werror` | Every compiler warning is an error |
| Error Prone and NullAway | Common bugs; null safety in packages marked `@NullMarked` (JSpecify) or listed by the module |
| Spotless (google-java-format) | Code format. Fix it with `./gradlew spotlessApply` |
| Checkstyle | Style rules in `config/checkstyle/checkstyle.xml`, with zero warnings allowed |
| SpotBugs | Bug patterns in the compiled code |
| JUnit 5 and JaCoCo | Tests run on the JUnit platform; JaCoCo writes XML and HTML reports after them |

### Service CI workflow

One workflow, `.github/workflows/ci.yml`, verifies the services of every module (A, B and C). It checks only what a change can affect, as `.github/scripts/detect-changes.py` determines it:

| Change | Checked |
| --- | --- |
| A service | That service |
| A library under `libs/` | The library, the projects that depend on it and, through `api` or `implementation`, the ones that depend on those |
| `libs/contracts/openapi/<service>.yaml` | That service and `libs/contracts` |
| `libs/contracts/identity/` | `identity-service` and `libs/contracts` |
| A version or library of `gradle/libs.versions.toml` | The projects that use it, read from their `build.gradle.kts` |
| A folder of `infra/local/` | The services whose build or sources name it |
| `build-logic/`, `config/`, the rest of `gradle/`, the root build files, `ci.yml` or its scripts | Everything |
| Anything whose effect cannot be determined, such as a removed service or a catalog entry that nobody or `build-logic` uses | Everything |
| A `README.md` | Nothing |

Declare a dependency on a library as `implementation(project(":libs:<name>"))`, on one line: written otherwise, a library change checks everything. The images are another matter: on every push to `qa`, `cd.yml` asks the ECR of each laboratory and builds the images that any of them does not have for that code (all of them in a new laboratory).

The jobs run in this order. Unit and functional tests run in parallel after the static analysis, and the image check goes last: it does not start when an earlier job fails.

| Job | What it does | Pull request to `dev` | Pull request to `qa` or `main` |
| --- | --- | --- | --- |
| 1. Detectar cambios | Selects the affected projects and images | Yes | Yes |
| 2. Análisis estático | Spotless, compilation (Error Prone, NullAway) and Checkstyle; SpotBugs and contract checks in the full run | Without SpotBugs and contract checks | Full |
| 3. Pruebas unitarias | `test`, including the ArchUnit suite, and the quality gates | Off | Yes |
| 4. Pruebas funcionales | `integrationTest` with Testcontainers | Off | Yes |
| 5. Comprobar imagen | Builds the image and starts it until it is ready; nothing is published | Off; when on, only if its Dockerfile or the build files change | `qa`: also when the service or a library changes. `main`: no |
| 6. Escaneo de secretos | Secrets in the tracked files; runs in parallel from the start | Yes | Yes |
| 7. Terraform | Format, `init`, `validate` and `test` of the modules and compositions; only when `infra/terraform` changes | Yes | Yes |
| 8. Contratos OpenAPI | Redocly lint of `libs/contracts/openapi`; only when the contracts change | Yes | Yes |
| 9. Pruebas de carga | k6 against the QA of every laboratory that is on (`tests/load`, `load` profile). Red when no laboratory can be tested or one does not answer ([setup](.github/ENVIRONMENT-SETUP.md)) | No | Yes. Also in a manual run with `pruebas_de_carga` |
| 10. Análisis SAST | SonarQube of the course with its quality gate, once per member with an enabled environment ([guide](docs/sonarqube.md)). Informs without blocking unless `SONAR_BLOCKING` is `true` | No | Yes |
| Resultado de CI | Required check: fails if any expected job did not succeed | Yes | Yes |

The summary of **Resultado de CI** (`.github/scripts/summarize-tests.py`), on the page of the run, is the evidence to link in a pull request. It shows one row per type of test (unit, of which architecture, functional and integration, Terraform, the checks of k6 and end-to-end) with its state and counts, and why a type did not run. Below it come the counts of each project, the domain line coverage, the measures of k6, the failed tests with their message and the result of every job. There is no suite of end-to-end tests yet, and the summary says so.

The unit-test job also uploads JUnit results and JaCoCo XML/HTML reports as artifacts on both successful and failed runs.

Of the other jobs, Gradle adds its table to that page only when a build fails, the secret scan only when there are exceptions and Terraform only when a check fails; the image check adds nothing, and the changed files of **1. Detectar cambios** are folded.

Tests and the image check are off in pull requests to `dev` to keep them short. To turn them on, set the repository variables `CI_UNITARIAS_EN_DEV`, `CI_FUNCIONALES_EN_DEV` or `CI_IMAGENES_EN_DEV` to `true` (**Settings > Secrets and variables > Actions > Variables**). While they are off, run `build` and `integrationTest` locally and, after changing how an image is built, `docker compose build <service>`; the pull request to `qa` checks the images again.

A new push to a pull request cancels the runs it replaces (`concurrency`), both here and in the commit check.

To repeat the static analysis of a pull request to `dev` for one service:

```bash
./gradlew :services:<service>:spotlessCheck :services:<service>:testClasses :services:<service>:integrationTestClasses :services:<service>:checkstyleMain :services:<service>:checkstyleTest :services:<service>:checkstyleIntegrationTest
```

In pull requests that target `qa` or `main`, with Java 21, for the selected projects (all of them when everything is checked). Changed services are tested in a job each; when the change reaches a library, everything affected is tested in a single job named `AFECTADOS`.

1. **Análisis estático** runs `check` without the unit tests.
2. **Pruebas unitarias** runs `test`, including the service's ArchUnit H1-H10 suite, and **Pruebas funcionales** runs `integrationTest` with Testcontainers.
3. The unit test job runs `.github/scripts/verify-quality-gates.py`, which reads the reports left by Gradle and requires:
   - A JUnit report of `ArquitecturaHexagonalTest` with at least one executed test, so the architecture gate cannot disappear unnoticed.
   - At least 80% JaCoCo line coverage for executable classes in the `domain` package.

A service with no executable domain lines yet is reported as not applicable; once domain code exists, the 80% threshold is enforced. The script reports every service that fails, not only the first one. Any build, test, architecture, integration or coverage failure blocks the workflow.

The workflow is a CI verification gate only. It does not publish images or deploy services; see [service image builds](.github/BUILD-IMAGES.md). The current `gitops/` directory has no deployment manifests, so a GitOps deployment trigger must be integrated only after its owning deployment repository and manifest contract are available.

### Rule H4: services never depend on services

A project can depend only on `libs/*`. If a build file declares `project(":services:...")` (and it is not the project itself), Gradle stops while configuring the build with a message that starts with `Rule H4 violated` and names both projects. There is no flag to skip the check: move the shared code to a library under `libs/` instead.

### JDK 21

Install JDK 21 before building. The Java 21 toolchain finds it on its own (Gradle looks in the usual install folders and in `JAVA_HOME`), so Gradle itself can run on a newer JDK. If no JDK 21 is found, the build fails with a message that lists the toolchains it looked for.

## Service ownership

Every service belongs to a module (A, B or C). What each one does is in the [services index](services/README.md).

| Module | Services |
| --- | --- |
| **A. Platform and external services** (12) | `identity`, `tenant`, `audit`, `integration`, `billing`, `regulation`, `file`, `directory`, `documentation`, `technical`, `agro`, `industrial` |
| **B. People, enrollment and support** (7) | `people`, `academic`, `enrollment`, `messaging`, `welfare`, `coexistence`, `document` |
| **C. Classroom, grades and risk** (10) | `classroom`, `content`, `assignment`, `quiz`, `grading`, `attendance`, `attendance-compliance`, `analytics`, `reporting`, `risk` |

Every name has the `-service` suffix (for example `services/grading-service/`). Module A also maintains the shared parts: `infra/`, `gitops/`, `build-logic/` and `libs/`.

## Branches and approval

- Permanent branches: `dev` (development), `qa` and `main` (production).
- Nobody pushes directly to them: everything goes through a pull request.
- In `dev` and `qa`, each person reviews and merges their own PR.
- The `qa` to `main` step is approved by the course instructor.
