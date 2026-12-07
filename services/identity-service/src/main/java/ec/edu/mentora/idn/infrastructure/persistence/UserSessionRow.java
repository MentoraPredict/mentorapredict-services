package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.session.SessionClient;
import ec.edu.mentora.idn.domain.session.UserSession;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;

/** Reads one session. */
final class UserSessionRow implements RowMapper<UserSession> {

  @Override
  public UserSession mapRow(ResultSet row, int index) throws SQLException {
    OffsetDateTime ended = row.getObject("ended_at", OffsetDateTime.class);
    return new UserSession(
        Objects.requireNonNull(row.getObject("session_id", UUID.class)),
        Objects.requireNonNull(row.getObject("user_id", UUID.class)),
        SessionClient.valueOf(Objects.requireNonNull(row.getString("client"))),
        SessionSourceColumns.read(row),
        moment(row, "started_at"),
        moment(row, "idle_until"),
        ended == null ? null : ended.toInstant());
  }

  private static Instant moment(ResultSet row, String column) throws SQLException {
    return Objects.requireNonNull(row.getObject(column, OffsetDateTime.class)).toInstant();
  }
}
