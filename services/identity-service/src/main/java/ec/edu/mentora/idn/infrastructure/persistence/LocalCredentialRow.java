package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.account.LocalAccount;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import ec.edu.mentora.idn.domain.emergency.FailedAttempts;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;

/** Reads one local account with its password hash and its failures. */
final class LocalCredentialRow implements RowMapper<LocalCredential> {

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
