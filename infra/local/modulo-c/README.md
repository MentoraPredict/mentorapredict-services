# Local Module C environment

This directory holds the assets of the `modulo-c` Compose profile. The profile is an overlay:
[`compose.modulo-c.yml`](../../../compose.modulo-c.yml) is applied on top of the Module A
[`compose.yml`](../../../compose.yml), which stays untouched.

## What it adds

- The ten Module C services, built from one parameterized Dockerfile.
- Valkey for `classroom-service` and `content-service`.
- LocalStack S3 and a bucket for the services that store files.
- An antivirus stub that always answers `clean`.
- `db-init`, which creates the `modulo_c` database in the Module A PostgreSQL instance.
- `seed`, which applies the Flyway seeds.

## Commands

From the repository root:

```bash
make up-c
make ps
make seed
make down
```

The same commands without `make`:

```bash
docker compose -f compose.yml -f compose.modulo-c.yml --profile modulo-c up -d --build \
  classroom-service content-service assignment-service quiz-service grading-service \
  attendance-service attendance-compliance-service analytics-service reporting-service risk-service
docker compose -f compose.yml -f compose.modulo-c.yml --profile modulo-c ps
docker compose -f compose.yml -f compose.modulo-c.yml --profile modulo-c down
```

`make seed` runs `db-init` and `seed` as one-shot containers, so it also works when only PostgreSQL
is running.

On a machine with little memory, start only some services with `SERVICES`; the dependencies and the
seeds are the same:

```bash
make up-c SERVICES=classroom-service
```

If Docker is not available on the development machine, the environment can be validated on a remote
Docker host. The connection and the one-time setup are in [`conectar-debian`](../../../conectar-debian).

## Seeds

`seeds/V1__create_seed_tables.sql` creates the fixture tables and their row-level security
policies. `seeds/V2__seed_modulo_c.sql` inserts:

| Entity | Count | Notes |
| --- | ---: | --- |
| Institution | 1 | `Unidad Educativa MentoraPredict`, AMIE `17H00001` |
| Teacher | 1 | `docente@mentora.local` |
| Classrooms | 3 | `Octavo A`, `Noveno B`, `Decimo C` |
| Students | 40 | `estudiante01@mentora.local` ... `estudiante40@mentora.local` |
| Enrollments | 40 | 14 / 13 / 13 across the classrooms |

All identifiers are deterministic. The Flyway history table prevents a second run from applying the
migrations again, and every insert uses `ON CONFLICT DO NOTHING`, so the data is never duplicated.

The seed schema is local fixture data, not the production schema of a service. Each service adds
its own migrations and tables when it is implemented.

## Local-only values

- PostgreSQL and Kafka are the Module A containers. The overlay adds an internal Kafka listener
  (`kafka:29092`) for containers and keeps `localhost:9092` for the host.
- LocalStack accepts any credentials; the profile uses `test` / `test`. No AWS account is needed.
- The database passwords are the development values `svc_migrator` and `svc_app` created by
  Module A. They are not secrets.
- The antivirus stub never scans bytes. Never use it outside local development.

## Reset

To recreate only the Module C data, without deleting Module A data:

```bash
docker compose -f compose.yml -f compose.modulo-c.yml exec postgres \
  psql -U mentora -d mentora -c 'DROP DATABASE IF EXISTS modulo_c WITH (FORCE);'
make seed
```

To remove the LocalStack bucket and its data, remove the `mentora-local_localstack-data` volume.
`make down -v` also deletes the Module A volumes, so use it only when you want to start from zero.

## Limitations

- The ten services are skeletons. Their endpoints, migrations and Kafka consumers come with their
  implementation stories.
- The local environment uses one `modulo_c` database for all ten services. QA uses one database per
  service; see `infra/terraform/compositions/80-modulo-c`.
