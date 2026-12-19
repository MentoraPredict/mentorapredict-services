package ec.edu.mentora.aud.infrastructure.persistence;

import ec.edu.mentora.aud.application.port.out.CheckpointStore;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.integrity.IntegrityCheckpoint;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The signed checkpoints in PostgreSQL. */
public final class JdbcCheckpointStore implements CheckpointStore {
  private static final String COLUMNS =
      "id, number, from_record_number, to_record_number, encode(records_hash, 'hex') as"
          + " records_hash, encode(previous_checkpoint_hash, 'hex') as previous_checkpoint_hash,"
          + " signed_at, key_id, encode(signature, 'base64') as signature";

  private final TenantJdbc db;

  public JdbcCheckpointStore(TenantJdbc db) {
    this.db = db;
  }

  @Override
  public Optional<IntegrityCheckpoint> last() {
    UUID tenant = db.tenant();
    return db.run(
        () ->
            db
                .jdbc()
                .query(
                    "select "
                        + COLUMNS
                        + " from aud.integrity_checkpoint where tenant_id = ?"
                        + " order by number desc limit 1",
                    (row, n) -> read(row),
                    tenant)
                .stream()
                .findFirst());
  }

  @Override
  public void append(IntegrityCheckpoint checkpoint) {
    UUID tenant = db.tenant();
    db.run(
        () ->
            db.jdbc()
                .update(
                    "insert into aud.integrity_checkpoint (tenant_id, number, id,"
                        + " from_record_number, to_record_number, records_hash,"
                        + " previous_checkpoint_hash, signed_at, key_id, signature)"
                        + " values (?, ?, ?, ?, ?, decode(?, 'hex'), decode(?, 'hex'), ?, ?,"
                        + " decode(?, 'base64'))",
                    tenant,
                    checkpoint.number(),
                    checkpoint.id(),
                    checkpoint.fromRecordNumber(),
                    checkpoint.toRecordNumber(),
                    checkpoint.recordsHash(),
                    checkpoint.previousCheckpointHash(),
                    checkpoint.signedAt().atOffset(ZoneOffset.UTC),
                    checkpoint.keyId(),
                    checkpoint.signature()));
  }

  @Override
  public Page<IntegrityCheckpoint> list(int limit, @Nullable String cursor) {
    UUID tenant = db.tenant();
    long before = cursor == null ? Long.MAX_VALUE : Cursors.decodeNumber(cursor);
    List<IntegrityCheckpoint> rows =
        db.run(
            () ->
                db.jdbc()
                    .query(
                        "select "
                            + COLUMNS
                            + " from aud.integrity_checkpoint where tenant_id = ? and number < ?"
                            + " order by number desc limit ?",
                        (row, n) -> read(row),
                        tenant,
                        before,
                        limit + 1));
    if (rows.size() <= limit) {
      return new Page<>(rows, null);
    }
    List<IntegrityCheckpoint> page = rows.subList(0, limit);
    return new Page<>(page, Cursors.encode(Long.toString(page.get(limit - 1).number())));
  }

  @Override
  public List<IntegrityCheckpoint> all() {
    UUID tenant = db.tenant();
    return db.run(
        () ->
            db.jdbc()
                .query(
                    "select "
                        + COLUMNS
                        + " from aud.integrity_checkpoint where tenant_id = ? order by number",
                    (row, n) -> read(row),
                    tenant));
  }

  private static IntegrityCheckpoint read(ResultSet row) throws SQLException {
    return new IntegrityCheckpoint(
        row.getObject("id", UUID.class),
        row.getLong("number"),
        row.getLong("from_record_number"),
        row.getLong("to_record_number"),
        row.getString("records_hash"),
        row.getString("previous_checkpoint_hash"),
        row.getObject("signed_at", OffsetDateTime.class).toInstant(),
        row.getString("key_id"),
        normalize(row.getString("signature")));
  }

  /** PostgreSQL wraps base64 text at 76 characters; the signature is kept in one line. */
  private static String normalize(String base64) {
    return Base64.getEncoder().encodeToString(Base64.getMimeDecoder().decode(base64));
  }
}
