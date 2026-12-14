# MPC-577: transactional outbox evidence

> Current candidate fix: `OutboxJdbc` uses Spring JDBC `DataSourceUtils` for
> acquisition and release in all three operations; a transaction-aware proxy is
> unwrapped to the target managed by Spring. The public constructor remains
> unchanged. `libs/platform` now has a runtime dependency on Spring JDBC, so
> review by the Platform owner is pending, including non-Spring consumers and
> connection-lifecycle compatibility. With `DataSourceTransactionManager`,
> business and outbox must use the same underlying DataSource and transaction;
> unrelated DataSources or transaction managers are not made atomic. Outside a
> Spring transaction, the connection is released normally. Existing production
> PEO, ACA and Identity outboxes do not use this adapter. The existing PostgreSQL
> characterization was updated to expect rollback for both source types, and
> adds commit, failed insertion and nontransactional append cases. These changes
> have not been executed yet; the historical results below predate the fix.

> Integration review: the PostgreSQL results below are historical baseline
> evidence. In `origin/dev` `2330a3a79ca403d80a9bd9a48f0cf7f71464c1a1`,
> `OutboxJdbc` still obtains connections directly and PEO/ACA production paths
> are unchanged relative to the tested baseline. The shared defect is not
> resolved by the merge; the proxy remains a proposed integration choice.

Baseline `287ac388eed909e86af03046177a94cfec3b16f8`. Results are scoped to
the concrete tests and data sources below, not a guarantee for every operation.

| Component | Boundary and connection | Outbox and delivery | Evidence / limitation |
| --- | --- | --- | --- |
| Shared `libs/platform` | `OutboxJdbc.append` calls `DataSource.getConnection()` and closes it. It does not use Spring `DataSourceUtils` or `JdbcTemplate`. | `JdbcOutboxStore` writes `outbox_message`; pending and mark also open connections. The shared model has no tenant field. | With a plain `DriverManagerDataSource` and `DataSourceTransactionManager`, a PostgreSQL test reproduced a committed orphan event after business rollback. A `TransactionAwareDataSourceProxy` around the same source caused both inserts to roll back. Other connection configurations were not tested. |
| PEO | Spring `@Transactional` application services call business and Outbox adapters using `JdbcTemplate`; the tested Boot configuration supplies one transaction manager and application DataSource. | `outbox_evento`, forced RLS and a restricted app role. `EventosPeo` derives tenant from `TenantContext`. | PostgreSQL integration tests exercised joint commit, rollback after both writes, and a duplicate-key failure of the Outbox insertion after the business insert. A separate pre-existing event was retained; the failed business row was absent. These are selected cases, not a proof for every command. |
| Identity | `InstitutionJdbc` uses a `TransactionTemplate` over its supplied `PlatformTransactionManager` and `JdbcTemplate`; account creation writes link, invitation and outbox inside its boundary. | `JdbcAccountOutbox` uses tenant-scoped queries and `FOR UPDATE SKIP LOCKED`; relay waits for Kafka and marks within its transaction. | Code inspection only for this activity. Do not infer that Keycloak's external side effect and PostgreSQL are one transaction. |
| ACA | Transactional JDBC adapters and `TenantContext` exist; no ACA outbox publisher was found in main sources. | No implemented ACA relay or approved event contract was identified. | Pending MPC-500; PEO is a reference, not an automatically reusable or already integrated solution. |

## PostgreSQL evidence and proposed shared fix

`OutboxCompartidoTransaccionIT` uses a disposable PostgreSQL 17 container,
Spring `DataSourceTransactionManager`, a standard `DriverManagerDataSource`,
and the actual unchanged `JdbcOutboxStore`. After both writes and a deliberate
exception, business count is zero and Outbox count is one with the plain data
source; with a `TransactionAwareDataSourceProxy` both counts are zero. This
reproduces the defect for that setup; a transaction-aware source may behave
differently and a single-connection pool may instead block. No shared code is
modified. The test is a characterization, not a passing regression of a fix.

Candidate options for the shared owner: use Spring-managed connection acquisition
and release (`DataSourceUtils`/`JdbcTemplate`) if Spring JDBC becomes an agreed
dependency, or explicitly require and wire `TransactionAwareDataSourceProxy`
around the same underlying DataSource managed by the transaction manager. The
owner must select and document one supported contract, fail or clearly reject
unsupported configurations where appropriate, and add a PostgreSQL regression
test that expects *both* rows absent after rollback and present after commit.
Also verify Outbox insert failure, existing callers, connection ownership and
tenant/schema requirements. The proxy experiment alone is not an approved fix.

`AtomicidadPeoIT` uses the existing restricted-role Testcontainers setup and
real service/JDBC code. Tests commit a person and event, throw after both writes,
and use a duplicate Outbox key to cause a real insertion failure after a business
insert; they verify the expected persisted rows. They check business visibility
in another tenant and count pending events by tenant. The relay's privileged
`peo_outbox_pendientes` function intentionally reads across tenants; filtering
its returned list in a test is **not** proof that this relay endpoint is tenant
isolated. The list is also limited to the first 100 pending events, so these
counts cannot exclude additional events outside that window. The Outbox adapter
sets the SQL context from its event's tenant;
current `EventosPeo` constructs that field from `TenantContext`. Review that
trust boundary and all entry paths before reusing it.

## Relay and downstream work

PEO's scheduled relay reads pending rows, sends with tenant key, waits for the
Kafka future, then marks published; failure increments attempts and leaves the
row pending. `RelayKafkaPeoTest` covers failure and acknowledgment with mocks;
`PublicacionOutboxIT` is a separate broker test. A crash after broker ACK but
before database marking can duplicate delivery; concurrent relays can also read
the same pending row because PEO's pending SQL does not claim or lock it. Consumer
deduplication by stable event ID is required. This is a design assessment, not
a demonstrated exactly-once guarantee or verified end-to-end delivery.

## Local validation

On the baseline above, six selected PostgreSQL integration tests passed with
zero failures or skips. `checkstyleIntegrationTest`, `spotbugsIntegrationTest`
and Spotless passed for the test sources. The two `RelayKafkaPeoTest` cases
passed with mocked Kafka; no new real-broker or crash test was executed.

```powershell
.\gradlew.bat :services:people-service:integrationTest --tests ec.edu.mentora.peo.OutboxCompartidoTransaccionIT --tests ec.edu.mentora.peo.AtomicidadPeoIT --tests ec.edu.mentora.peo.OutboxEventosIT :services:people-service:checkstyleIntegrationTest :services:people-service:spotbugsIntegrationTest --continue
.\gradlew.bat :services:people-service:test --tests ec.edu.mentora.peo.RelayKafkaPeoTest
```

For MPC-496, review PEO's command coverage, tenant boundary, failure recovery,
relay concurrency and event contracts; the earlier test `OutboxEventosIT`
assumed the privileged pending list was globally empty, so it was changed to
check its own tenant within the limited list and no longer starts an unnecessary
Kafka container. It also now requires the deliberate rollback exception to be
thrown; the former try/catch did not fail if the exception were absent.
For MPC-500, decide atomic ACA business/outbox storage, event schema, tenant and
relay contracts and concurrency with owners; PEO's transactional JdbcTemplate
pattern is a reference, not a dependency on a second service. Neither task is
implemented here.
