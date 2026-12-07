package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.session.CodeChallenge;
import ec.edu.mentora.idn.domain.session.SessionClient;
import ec.edu.mentora.idn.domain.session.SignInGrant;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;

/** Reads what a one-time code stands for. */
final class SignInGrantRow implements RowMapper<SignInGrant> {
  @Override
  public SignInGrant mapRow(ResultSet row, int index) throws SQLException {
    return new SignInGrant(
        Objects.requireNonNull(row.getObject("user_id", UUID.class)),
        SessionClient.valueOf(Objects.requireNonNull(row.getString("client"))),
        new CodeChallenge(Objects.requireNonNull(row.getString("code_challenge"))),
        SessionSourceColumns.read(row),
        Objects.requireNonNull(row.getObject("expires_at", OffsetDateTime.class)).toInstant());
  }
}
