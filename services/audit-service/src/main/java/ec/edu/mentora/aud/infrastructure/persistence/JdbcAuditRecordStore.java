package ec.edu.mentora.aud.infrastructure.persistence;

import ec.edu.mentora.aud.application.port.out.AuditRecordStore;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.integrity.ChainBreak;
import ec.edu.mentora.aud.domain.integrity.IntegrityVerification.Reason;
import ec.edu.mentora.aud.domain.record.ActorType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.AuditRecord;
import ec.edu.mentora.aud.domain.record.FieldChange;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import ec.edu.mentora.aud.domain.record.RecordResult;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The chain of records in PostgreSQL. The database numbers, hashes and refuses to change them. */
public final class JdbcAuditRecordStore implements AuditRecordStore {
  private static final String COLUMNS =
      "number, id, kind, origin, producer, producer_sequence, actor_type, actor_id,"
          + " resource_type, resource_id, purpose, result, occurred_at, recorded_at,"
          + " changes::text as changes, details::text as details, schema_version,"
          + " encode(previous_hash, 'hex') as previous_hash, encode(hash, 'hex') as hash";

  private static final String INSERT =
      "insert into aud.audit_record (tenant_id, id, kind, origin, producer, producer_sequence,"
          + " actor_type, actor_id, resource_type, resource_id, purpose, result, occurred_at,"
          + " changes, details, schema_version)"
          + " values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?)";

  // A record is broken when its hash is not what its columns give, when it does not follow the
  // hash of the record before it, or when the record before it is missing.
  private static final String FIRST_BREAK =
      "select r.number, case"
          + " when r.hash <> aud.record_hash(r) then 'RECORD_HASH_MISMATCH'"
          + " when r.number > 1 and p.number is null then 'MISSING_RECORD'"
          + " else 'CHAIN_LINK_BROKEN' end as reason"
          + " from aud.audit_record r"
          + " left join aud.audit_record p on p.tenant_id = r.tenant_id and p.number = r.number - 1"
          + " where r.tenant_id = ? and r.number >= ? and ("
          + " r.hash <> aud.record_hash(r)"
          + " or (r.number > 1 and p.number is null)"
          + " or (r.number = 1 and r.previous_hash <> decode(repeat('00', 32), 'hex'))"
          + " or (p.number is not null and r.previous_hash <> p.hash))"
          + " order by r.number limit 1";

  private final TenantJdbc db;

  public JdbcAuditRecordStore(TenantJdbc db) {
    this.db = db;
  }

  @Override
  public boolean append(AuditEntry entry) {
    return db.run(
        () ->
            db.jdbc()
                    .update(
                        INSERT,
                        statement -> {
                          setUuid(statement, 1, entry.tenantId());
                          setUuid(statement, 2, entry.id());
                          statement.setString(3, entry.kind().name());
                          statement.setString(4, entry.origin().name());
                          statement.setString(5, entry.producer());
                          setLong(statement, 6, entry.producerSequence());
                          statement.setString(7, entry.actorType().name());
                          setUuid(statement, 8, entry.actorId());
                          statement.setString(9, entry.resourceType());
                          setUuid(statement, 10, entry.resourceId());
                          statement.setString(11, entry.purpose());
                          statement.setString(12, entry.result().name());
                          statement.setObject(13, atUtc(entry.occurredAt()));
                          statement.setString(14, changesJson(entry.changes()));
                          statement.setString(15, Json.write(entry.details()));
                          statement.setInt(16, entry.schemaVersion());
                        })
                == 1);
  }

  @Override
  public Page<AuditRecord> list(RecordFilter filter, int limit, @Nullable String cursor) {
    StringBuilder sql =
        new StringBuilder("select ")
            .append(COLUMNS)
            .append(" from aud.audit_record where tenant_id = ?");
    List<Object> arguments = new ArrayList<>();
    UUID tenant = db.tenant();
    arguments.add(tenant);
    if (cursor != null) {
      sql.append(" and number < ?");
      arguments.add(Cursors.decodeNumber(cursor));
    }
    add(sql, arguments, "actor_id = ?", filter.actorId());
    add(sql, arguments, "resource_type = ?", filter.resourceType());
    add(sql, arguments, "resource_id = ?", filter.resourceId());
    add(sql, arguments, "kind = ?", filter.kind() == null ? null : filter.kind().name());
    add(sql, arguments, "producer = ?", filter.producer());
    add(sql, arguments, "occurred_at >= ?", filter.from() == null ? null : atUtc(filter.from()));
    add(sql, arguments, "occurred_at < ?", filter.to() == null ? null : atUtc(filter.to()));
    sql.append(" order by number desc limit ?");
    arguments.add(limit + 1);
    List<AuditRecord> rows =
        db.run(
            () ->
                db.jdbc()
                    .query(sql.toString(), (row, n) -> read(tenant, row), arguments.toArray()));
    if (rows.size() <= limit) {
      return new Page<>(rows, null);
    }
    List<AuditRecord> page = rows.subList(0, limit);
    return new Page<>(page, Cursors.encode(Long.toString(page.get(limit - 1).number())));
  }

  @Override
  public Optional<AuditRecord> find(UUID recordId) {
    UUID tenant = db.tenant();
    return db.run(
        () ->
            db
                .jdbc()
                .query(
                    "select " + COLUMNS + " from aud.audit_record where tenant_id = ? and id = ?",
                    (row, n) -> read(tenant, row),
                    tenant,
                    recordId)
                .stream()
                .findFirst());
  }

  @Override
  public Optional<ChainBreak> firstBreak(long fromNumber) {
    UUID tenant = db.tenant();
    return db.run(
        () ->
            db
                .jdbc()
                .query(
                    FIRST_BREAK,
                    (row, n) ->
                        new ChainBreak(
                            row.getLong("number"), Reason.valueOf(row.getString("reason"))),
                    tenant,
                    fromNumber)
                .stream()
                .findFirst());
  }

  @Override
  public long lastNumber() {
    UUID tenant = db.tenant();
    return db.run(
        () -> {
          @Nullable Long last =
              db.jdbc()
                  .queryForObject(
                      "select coalesce(max(number), 0) from aud.audit_record where tenant_id = ?",
                      Long.class,
                      tenant);
          return last == null ? Long.valueOf(0L) : last;
        });
  }

  @Override
  public Optional<String> hashOf(long number) {
    UUID tenant = db.tenant();
    return db.run(
        () ->
            db
                .jdbc()
                .queryForList(
                    "select encode(hash, 'hex') from aud.audit_record"
                        + " where tenant_id = ? and number = ?",
                    String.class,
                    tenant,
                    number)
                .stream()
                .findFirst());
  }

  private static void add(
      StringBuilder sql, List<Object> arguments, String condition, @Nullable Object value) {
    if (value != null) {
      sql.append(" and ").append(condition);
      arguments.add(value);
    }
  }

  private static AuditRecord read(UUID tenant, ResultSet row) throws SQLException {
    @Nullable String changes = row.getString("changes");
    long sequence = row.getLong("producer_sequence");
    @Nullable Long producerSequence = row.wasNull() ? null : sequence;
    AuditEntry entry =
        new AuditEntry(
            tenant,
            row.getObject("id", UUID.class),
            RecordKind.valueOf(row.getString("kind")),
            RecordOrigin.valueOf(row.getString("origin")),
            row.getString("producer"),
            producerSequence,
            ActorType.valueOf(row.getString("actor_type")),
            row.getObject("actor_id", UUID.class),
            row.getString("resource_type"),
            row.getObject("resource_id", UUID.class),
            row.getString("purpose"),
            RecordResult.valueOf(row.getString("result")),
            row.getObject("occurred_at", OffsetDateTime.class).toInstant(),
            changes == null ? List.of() : readChanges(changes),
            Json.object(row.getString("details")),
            row.getInt("schema_version"));
    return new AuditRecord(
        entry,
        row.getLong("number"),
        row.getObject("recorded_at", OffsetDateTime.class).toInstant(),
        row.getString("previous_hash"),
        row.getString("hash"));
  }

  private static List<FieldChange> readChanges(String json) {
    List<FieldChange> changes = new ArrayList<>();
    for (Map<String, Object> change : Json.objects(json)) {
      changes.add(
          new FieldChange(
              String.valueOf(change.get("field")),
              text(change, "beforeFingerprint"),
              text(change, "afterFingerprint"),
              text(change, "before"),
              text(change, "after")));
    }
    return changes;
  }

  private static @Nullable String changesJson(List<FieldChange> changes) {
    if (changes.isEmpty()) {
      return null;
    }
    List<Map<String, Object>> list = new ArrayList<>();
    for (FieldChange change : changes) {
      Map<String, Object> item = new java.util.LinkedHashMap<>();
      item.put("field", change.field());
      put(item, "beforeFingerprint", change.beforeFingerprint());
      put(item, "afterFingerprint", change.afterFingerprint());
      put(item, "before", change.before());
      put(item, "after", change.after());
      list.add(item);
    }
    return Json.write(list);
  }

  private static void put(Map<String, Object> item, String key, @Nullable String value) {
    if (value != null) {
      item.put(key, value);
    }
  }

  private static @Nullable String text(Map<String, Object> item, String key) {
    return item.get(key) instanceof String value ? value : null;
  }

  private static OffsetDateTime atUtc(Instant instant) {
    return instant.atOffset(ZoneOffset.UTC);
  }

  private static void setUuid(PreparedStatement statement, int index, @Nullable UUID value)
      throws SQLException {
    if (value == null) {
      statement.setNull(index, Types.OTHER);
    } else {
      statement.setObject(index, value);
    }
  }

  private static void setLong(PreparedStatement statement, int index, @Nullable Long value)
      throws SQLException {
    if (value == null) {
      statement.setNull(index, Types.BIGINT);
    } else {
      statement.setLong(index, value);
    }
  }
}
