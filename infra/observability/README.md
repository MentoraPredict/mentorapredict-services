# Monitoring

Traces, metrics and logs of the services with OpenTelemetry, as described in `DOC-A-INF-08`.

```text
service + OpenTelemetry agent --OTLP--> collector --> Tempo       (traces)
                                                  --> Prometheus  (metrics)
                                                  --> Loki        (logs)
                                                      Grafana reads the three
```

## Run it locally

```bash
docker compose -f compose.yml -f compose.observability.yml up -d --build
```

Profiles are added as with `compose.yml` alone. `tenant-service` also needs the `authorization-state` profile
and `identity-service` writing to Valkey:

```bash
IDN_AUTHORIZATION_STATE_PUBLISH_ENABLED=true docker compose -f compose.yml -f compose.observability.yml \
  --profile tenant --profile authorization-state up -d --build
```

Then open Grafana at
<http://localhost:3000> (`admin` / `grafana_local`): the dashboard is in the `modulo-a` folder,
traces and logs are under *Explore*. Prometheus and its alert rules are at <http://localhost:9090>.

## How the services are instrumented

The images of `identity-service`, `tenant-service` and `audit-service` carry the OpenTelemetry Java
agent at `/opt/opentelemetry-javaagent.jar`. It instruments HTTP, JDBC, Kafka and Redis without code,
sends the trace context in the `traceparent` header and puts `trace_id` and `span_id` in the logging
context. It is off unless `JAVA_TOOL_OPTIONS` names it, as `compose.observability.yml` does.

Every process sets `OTEL_SERVICE_NAME` and, in `OTEL_RESOURCE_ATTRIBUTES`,
`deployment.environment`, `cloud.region`, `service.version` and `modulo`.

To add a service: copy the `ADD` step of one of those Dockerfiles, add the service to
`compose.observability.yml` and to the list of the dashboard of its module.

## The outbox

A relay publishes from its own thread, later. So that the event stays in the trace of the request,
the transaction leaves its `traceparent` in `app.traceparent`, the outbox table saves it by default
and the relay publishes inside it (`ec.edu.mentora.platform.trace.TraceParent`). A new outbox needs
the column and the relay; its inserts do not change.

## Personal data

Services must not put names, emails, identity numbers or grades in spans, metric labels or log
messages. The collector is the second line of defence: it drops paths, query strings, client
addresses and message keys, and masks emails, ten-digit numbers and the values of database key
errors. A new attribute that could identify a person is added to `transform/redact` in
`otel-collector.yml`.

## Not covered yet

- **The institution in spans.** `mentora.tenant.id` is only in the logs.
- **AWS.** `infra/terraform/compositions/69-observability` deploys the stack; it has not been applied yet.
- **Metrics.** They arrive over OTLP, so `/actuator/prometheus` is not exposed.
