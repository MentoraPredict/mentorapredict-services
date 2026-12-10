package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.account.LocalCredentialStorePort;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.FailedAttempts;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

/** Credentials of the local accounts. Reading one locks its row until the transaction ends. */
@Component
final class JdbcLocalCredentialStore implements LocalCredentialStorePort {
  private static final String COLUMNS =
      "select user_id, username, password_temporary, password_hash, failed_attempts, locked_until"
          + " from idn.local_accounts where tenant_id = ?";

  private final InstitutionJdbc db;

  JdbcLocalCredentialStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public <T> T inTransaction(UUID institutionId, Supplier<T> operation) {
    return db.run(institutionId, operation);
  }

  @Override
  public Optional<LocalCredential> findByUsername(UUID institutionId, String username) {
    return find(institutionId, COLUMNS + " and username = ? for update", username);
  }

  @Override
  public Optional<LocalCredential> findByUser(UUID institutionId, UUID userId) {
    return find(institutionId, COLUMNS + " and user_id = ? for update", userId);
  }

  @Override
  public void save(UUID institutionId, LocalCredential credential) {
    var lockedUntil = credential.failures().lockedUntil();
    db.run(
        institutionId,
        () ->
            db.jdbc()
                .update(
                    """
                    update idn.local_accounts
                    set password_hash = ?, password_temporary = ?, failed_attempts = ?,
                        locked_until = ?
                    where tenant_id = ? and user_id = ?
                    """,
                    credential.passwordHash(),
                    credential.account().temporaryPassword(),
                    credential.failures().count(),
                    lockedUntil == null
                        ? null
                        : OffsetDateTime.ofInstant(lockedUntil, ZoneOffset.UTC),
                    institutionId,
                    credential.account().userId()));
  }

  private Optional<LocalCredential> find(UUID institutionId, String query, Object wanted) {
    return db.run(
        institutionId,
        () ->
            db.jdbc().query(query, new LocalCredentialRow(), institutionId, wanted).stream()
                .findFirst());
  }

  /** Reads one local account with its password hash and its failures. */
  private static final class LocalCredentialRow implements RowMapper<LocalCredential> {

    @Override
    public LocalCredential mapRow(ResultSet row, int index) throws SQLException {
      OffsetDateTime lockedUntil = row.getObject("locked_until", OffsetDateTime.class);
      return new LocalCredential(
          new LocalAccount(
              Objects.requireNonNull(row.getObject("user_id", UUID.class)),
              Objects.requireNonNull(row.getString("username")),
              row.getBoolean("password_temporary")),
          Objects.requireNonNull(row.getString("password_hash")),
          new FailedAttempts(
              row.getInt("failed_attempts"), lockedUntil == null ? null : lockedUntil.toInstant()));
    }
  }
}
