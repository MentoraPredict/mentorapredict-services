package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyFactors;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUse;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUsername;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.FailedAttempts;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

/** Emergency accounts in PostgreSQL, isolated by row-level security. */
@Component
final class JdbcEmergencyAccountStore implements EmergencyAccountStorePort {
  private final InstitutionJdbc db;

  JdbcEmergencyAccountStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public Optional<EmergencyAccount> find(UUID institutionId, EmergencyUsername username) {
    return db.run(
        institutionId,
        () ->
            db
                .jdbc()
                .query(
                    "select account_id, username, active, password_hash, second_factor,"
                        + " last_used_step, failed_attempts, locked_until"
                        + " from idn.emergency_accounts where tenant_id = ? and username = ?",
                    new EmergencyAccountRow(),
                    institutionId,
                    username.value())
                .stream()
                .findFirst());
  }

  @Override
  public boolean hasActive(UUID institutionId) {
    return db.run(
        institutionId,
        () ->
            Boolean.TRUE.equals(
                db.jdbc()
                    .queryForObject(
                        "select exists (select 1 from idn.emergency_accounts"
                            + " where tenant_id = ? and active)",
                        Boolean.class,
                        institutionId)));
  }

  @Override
  public boolean isActive(UUID institutionId, UUID accountId) {
    return db.run(
        institutionId,
        () ->
            Boolean.TRUE.equals(
                db.jdbc()
                    .queryForObject(
                        "select exists (select 1 from idn.emergency_accounts"
                            + " where tenant_id = ? and account_id = ? and active)",
                        Boolean.class,
                        institutionId,
                        accountId)));
  }

  @Override
  public void save(UUID institutionId, EmergencyAccount account) {
    db.run(institutionId, () -> EmergencyStatements.save(db.jdbc(), institutionId, account));
  }

  @Override
  public void record(UUID institutionId, EmergencyUse use) {
    db.run(institutionId, () -> EmergencyStatements.record(db.jdbc(), institutionId, use));
  }

  @Override
  public <T> T inTransaction(UUID institutionId, String username, Supplier<T> operation) {
    return db.run(
        institutionId,
        () -> {
          db.jdbc()
              .query(
                  "select pg_advisory_xact_lock(hashtextextended(?, 0))",
                  row -> {},
                  "idn:emergency:"
                      + institutionId
                      + ":"
                      + username.strip().toLowerCase(Locale.ROOT));
          return operation.get();
        });
  }

  /** How an emergency account is read from its table. */
  private static final class EmergencyAccountRow implements RowMapper<EmergencyAccount> {

    @Override
    public EmergencyAccount mapRow(ResultSet row, int index) throws SQLException {
      OffsetDateTime locked = row.getObject(8, OffsetDateTime.class);
      return new EmergencyAccount(
          Objects.requireNonNull(row.getObject(1, UUID.class)),
          new EmergencyUsername(row.getString(2)),
          row.getBoolean(3),
          new EmergencyFactors(row.getString(4), row.getString(5), row.getLong(6)),
          new FailedAttempts(row.getInt(7), locked == null ? null : locked.toInstant()));
    }
  }

  /** The writes of the emergency accounts, inside the transaction of the caller. */
  private static final class EmergencyStatements {
    private static final Logger LOG = LoggerFactory.getLogger(EmergencyStatements.class);

    private EmergencyStatements() {}

    static int save(JdbcTemplate jdbc, UUID institutionId, EmergencyAccount account) {
      var lockedUntil = account.failures().lockedUntil();
      return jdbc.update(
          """
          insert into idn.emergency_accounts (tenant_id, account_id, username, active,
              password_hash, second_factor, last_used_step, failed_attempts, locked_until)
          values (?, ?, ?, ?, ?, ?, ?, ?, ?)
          on conflict (tenant_id, account_id) do update set active = excluded.active,
              password_hash = excluded.password_hash, second_factor = excluded.second_factor,
              last_used_step = excluded.last_used_step,
              failed_attempts = excluded.failed_attempts, locked_until = excluded.locked_until
          """,
          institutionId,
          account.id(),
          account.username().value(),
          account.active(),
          account.factors().passwordHash(),
          account.factors().sealedSecondFactor(),
          account.factors().lastUsedStep(),
          account.failures().count(),
          lockedUntil == null ? null : OffsetDateTime.ofInstant(lockedUntil, ZoneOffset.UTC));
    }

    /** Records a use and logs it: every use of an emergency account is worth an alert. */
    static int record(JdbcTemplate jdbc, UUID institutionId, EmergencyUse use) {
      LOG.warn(
          "Emergency account use: action={} outcome={} accountId={} institutionId={}",
          use.action(),
          use.outcome(),
          use.accountId() == null ? "unknown" : use.accountId(),
          institutionId);
      return jdbc.update(
          "insert into idn.emergency_uses (tenant_id, username, account_id, action, outcome)"
              + " values (?, ?, ?, ?, ?)",
          institutionId,
          use.username().value(),
          use.accountId(),
          use.action().name(),
          use.outcome().name());
    }
  }
}
