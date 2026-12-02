package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.domain.EmergencyAccount;
import ec.edu.mentora.idn.domain.EmergencyFactors;
import ec.edu.mentora.idn.domain.EmergencyUsername;
import ec.edu.mentora.idn.domain.FailedAttempts;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;

/** How an emergency account is read from its table. */
final class EmergencyAccountRow implements RowMapper<EmergencyAccount> {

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
