package ec.edu.mentora.aud.infrastructure.persistence;

import ec.edu.mentora.aud.application.port.out.ActivityReader;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Measures the stored records with SQL, so no record travels to the service to be counted. */
public final class JdbcActivityReader implements ActivityReader {
  private final TenantJdbc db;

  public JdbcActivityReader(TenantJdbc db) {
    this.db = db;
  }

  @Override
  public List<ActorVolume> accessVolumes(Instant windowStart, Instant baselineStart) {
    UUID tenant = db.tenant();
    OffsetDateTime window = windowStart.atOffset(ZoneOffset.UTC);
    OffsetDateTime baseline = baselineStart.atOffset(ZoneOffset.UTC);
    double days = Math.max(1.0, Duration.between(baselineStart, windowStart).toSeconds() / 86400.0);
    // Reading the audit log is recorded as an access by this service; it is left out so that
    // browsing the log does not raise alerts about itself.
    return db.run(
        () ->
            db.jdbc()
                .query(
                    "select actor_id,"
                        + " count(*) filter (where occurred_at >= ?) as in_window,"
                        + " count(*) filter (where occurred_at < ?)::float8 / ? as baseline"
                        + " from aud.audit_record"
                        + " where tenant_id = ? and kind = 'ACCESS' and actor_id is not null"
                        + " and producer <> 'audit-service' and occurred_at >= ?"
                        + " group by actor_id"
                        + " having count(*) filter (where occurred_at >= ?) > 0",
                    (row, n) ->
                        new ActorVolume(
                            row.getObject("actor_id", UUID.class),
                            row.getLong("in_window"),
                            row.getDouble("baseline")),
                    window,
                    window,
                    days,
                    tenant,
                    baseline,
                    window));
  }

  @Override
  public List<SequenceGap> sequenceGaps(Instant settledBefore) {
    UUID tenant = db.tenant();
    OffsetDateTime limit = settledBefore.atOffset(ZoneOffset.UTC);
    // A number is missing when two stored numbers of one producer are not consecutive. The later
    // one must have been stored before the limit: the records of a producer reach the service
    // through several partitions and arrive out of order, so recent gaps may still fill.
    return db.run(
        () ->
            db.jdbc()
                .query(
                    "select producer, prev + 1 as from_sequence, seq - 1 as to_sequence"
                        + " from (select producer, seq, stored_at,"
                        + " lag(seq) over (partition by producer order by seq) as prev"
                        + " from (select producer, producer_sequence as seq,"
                        + " min(recorded_at) as stored_at from aud.audit_record"
                        + " where tenant_id = ? and origin = 'REPORTED'"
                        + " group by producer, producer_sequence) numbers) ordered"
                        + " where prev is not null and seq - prev > 1"
                        + " and stored_at < ? order by producer, seq",
                    (row, n) ->
                        new SequenceGap(
                            row.getString("producer"),
                            row.getLong("from_sequence"),
                            row.getLong("to_sequence")),
                    tenant,
                    limit));
  }

  @Override
  public List<ProducerActivity> producerActivity() {
    UUID tenant = db.tenant();
    return db.run(
        () ->
            db.jdbc()
                .query(
                    "select producer, max(recorded_at) as last_recorded_at"
                        + " from aud.audit_record where tenant_id = ? and origin = 'REPORTED'"
                        + " group by producer order by producer",
                    (row, n) ->
                        new ProducerActivity(
                            row.getString("producer"),
                            row.getObject("last_recorded_at", OffsetDateTime.class).toInstant()),
                    tenant));
  }
}
