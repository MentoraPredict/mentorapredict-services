package ec.edu.mentora.aud.infrastructure.persistence;

import ec.edu.mentora.aud.application.port.out.BreachStore;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.breach.AffectedResource;
import ec.edu.mentora.aud.domain.breach.Breach;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The breaches in PostgreSQL. A breach, what it reached and the event that announces it are written
 * in one transaction. The event carries no summary and no identifiers of the data reached.
 */
public final class JdbcBreachStore implements BreachStore {
  private static final String EVENT_TYPE = "EVT-AUD-BrechaRegistrada";
  private static final String COLUMNS =
      "id, registered_at, registered_by, known_at, summary, period_from, period_to, actor_id,"
          + " resource_type";

  private final TenantJdbc db;

  public JdbcBreachStore(TenantJdbc db) {
    this.db = db;
  }

  @Override
  public List<AffectedResource> reached(
      Instant from, Instant to, @Nullable UUID actorId, @Nullable String resourceType) {
    UUID tenant = db.tenant();
    String actor = actorId == null ? null : actorId.toString();
    return db.run(
        () ->
            db.jdbc()
                .query(
                    // Reported records are the ones about personal data; the rest are derived.
                    "select distinct resource_type, resource_id from aud.audit_record"
                        + " where tenant_id = ? and origin = 'REPORTED' and result = 'ALLOWED'"
                        + " and occurred_at >= ? and occurred_at < ?"
                        + " and (?::text is null or actor_id = ?::uuid)"
                        + " and (?::text is null or resource_type = ?)"
                        + " order by resource_type, resource_id",
                    (row, n) -> resource(row),
                    tenant,
                    utc(from),
                    utc(to),
                    actor,
                    actor,
                    resourceType,
                    resourceType));
  }

  @Override
  public void add(Breach breach, List<AffectedResource> affected) {
    db.run(
        () -> {
          insert(breach);
          insert(breach, affected);
          announce(breach, affected.size());
          return true;
        });
  }

  private void insert(Breach breach) {
    db.jdbc()
        .update(
            "insert into aud.breach (tenant_id, "
                + COLUMNS
                + ") values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            breach.tenantId(),
            breach.id(),
            utc(breach.registeredAt()),
            breach.registeredBy(),
            utc(breach.knownAt()),
            breach.summary(),
            utc(breach.from()),
            utc(breach.to()),
            breach.actorId(),
            breach.resourceType());
  }

  private void insert(Breach breach, List<AffectedResource> affected) {
    db.jdbc()
        .batchUpdate(
            "insert into aud.breach_affected (tenant_id, breach_id, resource_type, resource_id)"
                + " values (?, ?, ?, ?)",
            affected.stream()
                .map(
                    resource ->
                        new Object[] {
                          breach.tenantId(),
                          breach.id(),
                          resource.resourceType(),
                          resource.resourceId()
                        })
                .toList());
  }

  private void announce(Breach breach, int affected) {
    db.jdbc()
        .update(
            "insert into aud.alert_outbox (id, tenant_id, kafka_key, payload, occurred_at)"
                + " values (?, ?, ?, ?, ?)",
            breach.id(),
            breach.tenantId(),
            breach.tenantId() + ":" + breach.id(),
            event(breach, affected),
            utc(breach.registeredAt()));
  }

  @Override
  public Page<Breach> list(int limit, @Nullable String cursor) {
    UUID tenant = db.tenant();
    // Breach ids are UUID version 7, so they grow with time and order the listing.
    UUID before = cursor == null ? new UUID(-1L, -1L) : Cursors.decodeId(cursor);
    List<Breach> rows =
        db.run(
            () ->
                db.jdbc()
                    .query(
                        "select "
                            + COLUMNS
                            + " from aud.breach where tenant_id = ? and id < ?"
                            + " order by id desc limit ?",
                        (row, n) -> read(tenant, row),
                        tenant,
                        before,
                        limit + 1));
    if (rows.size() <= limit) {
      return new Page<>(rows, null);
    }
    List<Breach> page = rows.subList(0, limit);
    return new Page<>(page, Cursors.encode(page.get(limit - 1).id().toString()));
  }

  @Override
  public Optional<Breach> find(UUID breachId) {
    UUID tenant = db.tenant();
    return db
        .run(
            () ->
                db.jdbc()
                    .query(
                        "select " + COLUMNS + " from aud.breach where tenant_id = ? and id = ?",
                        (row, n) -> read(tenant, row),
                        tenant,
                        breachId))
        .stream()
        .findFirst();
  }

  @Override
  public List<AffectedResource> affectedBy(UUID breachId) {
    UUID tenant = db.tenant();
    return db.run(
        () ->
            db.jdbc()
                .query(
                    "select resource_type, resource_id from aud.breach_affected"
                        + " where tenant_id = ? and breach_id = ?"
                        + " order by resource_type, resource_id",
                    (row, n) -> resource(row),
                    tenant,
                    breachId));
  }

  private static AffectedResource resource(ResultSet row) throws SQLException {
    return new AffectedResource(
        row.getString("resource_type"), row.getObject("resource_id", UUID.class));
  }

  private static Breach read(UUID tenant, ResultSet row) throws SQLException {
    return new Breach(
        row.getObject("id", UUID.class),
        tenant,
        instant(row, "registered_at"),
        row.getObject("registered_by", UUID.class),
        instant(row, "known_at"),
        row.getString("summary"),
        instant(row, "period_from"),
        instant(row, "period_to"),
        row.getObject("actor_id", UUID.class),
        row.getString("resource_type"));
  }

  private static Instant instant(ResultSet row, String column) throws SQLException {
    return row.getObject(column, OffsetDateTime.class).toInstant();
  }

  private static OffsetDateTime utc(Instant instant) {
    return instant.atOffset(ZoneOffset.UTC);
  }

  /** The event as a CloudEvents 1.0 envelope, like the other events of the platform. */
  private static String event(Breach breach, int affected) {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("breachId", breach.id().toString());
    data.put("knownAt", breach.knownAt().toString());
    data.put("noticeDeadline", breach.noticeDeadline().toString());
    data.put("affectedCount", affected);
    Map<String, Object> envelope = new LinkedHashMap<>();
    envelope.put("specversion", "1.0");
    envelope.put("id", breach.id().toString());
    envelope.put("type", EVENT_TYPE);
    envelope.put("source", "urn:mentora:audit-service");
    envelope.put("tenantid", breach.tenantId().toString());
    envelope.put("time", breach.registeredAt().toString());
    envelope.put("data", data);
    return Json.write(envelope);
  }
}
