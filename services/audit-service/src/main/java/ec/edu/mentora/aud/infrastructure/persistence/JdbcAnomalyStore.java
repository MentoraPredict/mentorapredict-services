package ec.edu.mentora.aud.infrastructure.persistence;

import ec.edu.mentora.aud.application.port.out.AnomalyStore;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.anomaly.AnomalyAlert;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The alerts in PostgreSQL. Each new alert queues its event in the same transaction, so an alert
 * never exists without its event and the event is never published for an alert that was not kept.
 */
public final class JdbcAnomalyStore implements AnomalyStore {
  /** The topic the alert events go to. */
  public static final String TOPIC = "mp.audit.anomalia.v1";

  private static final String EVENT_TYPE = "EVT-AUD-AccesoAnomaloDetectado";
  private static final String COLUMNS =
      "id, type, detected_at, actor_id, producer, dedup_key, details::text as details";

  private final TenantJdbc db;

  public JdbcAnomalyStore(TenantJdbc db) {
    this.db = db;
  }

  @Override
  public boolean add(AnomalyAlert alert) {
    UUID tenant = db.tenant();
    return db.run(
        () -> {
          int inserted =
              db.jdbc()
                  .update(
                      "insert into aud.anomaly_alert (tenant_id, id, type, detected_at, actor_id,"
                          + " producer, dedup_key, details) values (?, ?, ?, ?, ?, ?, ?, ?::jsonb)"
                          + " on conflict (tenant_id, dedup_key) do nothing",
                      tenant,
                      alert.id(),
                      alert.type().name(),
                      alert.detectedAt().atOffset(ZoneOffset.UTC),
                      alert.actorId(),
                      alert.producer(),
                      alert.dedupKey(),
                      Json.write(alert.details()));
          if (inserted == 0) {
            return false;
          }
          db.jdbc()
              .update(
                  "insert into aud.alert_outbox (id, tenant_id, kafka_key, payload, occurred_at)"
                      + " values (?, ?, ?, ?, ?)",
                  alert.id(),
                  tenant,
                  tenant + ":" + alert.id(),
                  event(alert),
                  alert.detectedAt().atOffset(ZoneOffset.UTC));
          return true;
        });
  }

  @Override
  public Page<AnomalyAlert> list(@Nullable AnomalyType type, int limit, @Nullable String cursor) {
    UUID tenant = db.tenant();
    // Alert ids are UUID version 7, so they grow with time and order the listing.
    UUID before = cursor == null ? new UUID(-1L, -1L) : Cursors.decodeId(cursor);
    String typeName = type == null ? null : type.name();
    List<AnomalyAlert> rows =
        db.run(
            () ->
                db.jdbc()
                    .query(
                        "select "
                            + COLUMNS
                            + " from aud.anomaly_alert where tenant_id = ?"
                            + " and (?::text is null or type = ?) and id < ?"
                            + " order by id desc limit ?",
                        (row, n) -> read(tenant, row),
                        tenant,
                        typeName,
                        typeName,
                        before,
                        limit + 1));
    if (rows.size() <= limit) {
      return new Page<>(rows, null);
    }
    List<AnomalyAlert> page = rows.subList(0, limit);
    return new Page<>(page, Cursors.encode(page.get(limit - 1).id().toString()));
  }

  private static AnomalyAlert read(UUID tenant, ResultSet row) throws SQLException {
    return new AnomalyAlert(
        row.getObject("id", UUID.class),
        tenant,
        AnomalyType.valueOf(row.getString("type")),
        row.getObject("detected_at", OffsetDateTime.class).toInstant(),
        row.getObject("actor_id", UUID.class),
        row.getString("producer"),
        row.getString("dedup_key"),
        Json.object(row.getString("details")));
  }

  /** The event as a CloudEvents 1.0 envelope, like the other events of the platform. */
  private static String event(AnomalyAlert alert) {
    Map<String, Object> data = new HashMap<>();
    data.put("alertId", alert.id().toString());
    data.put("anomalyType", alert.type().name());
    if (alert.actorId() != null) {
      data.put("actorId", alert.actorId().toString());
    }
    if (alert.producer() != null) {
      data.put("producer", alert.producer());
    }
    data.put("details", alert.details());
    Map<String, Object> envelope = new HashMap<>();
    envelope.put("specversion", "1.0");
    envelope.put("id", alert.id().toString());
    envelope.put("type", EVENT_TYPE);
    envelope.put("source", "urn:mentora:audit-service");
    envelope.put("tenantid", alert.tenantId().toString());
    envelope.put("time", alert.detectedAt().toString());
    envelope.put("data", data);
    return Json.write(envelope);
  }
}
