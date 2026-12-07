package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.session.CodeChallenge;
import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.idn.domain.session.SessionClient;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;

/** Reads one pending sign-in. */
final class PendingSignInRow implements RowMapper<PendingSignIn> {
  @Override
  public PendingSignIn mapRow(ResultSet row, int index) throws SQLException {
    return new PendingSignIn(
        Objects.requireNonNull(row.getObject("method_id", UUID.class)),
        SessionClient.valueOf(Objects.requireNonNull(row.getString("client"))),
        URI.create(Objects.requireNonNull(row.getString("return_to"))),
        new CodeChallenge(Objects.requireNonNull(row.getString("code_challenge"))),
        Objects.requireNonNull(row.getObject("expires_at", OffsetDateTime.class)).toInstant());
  }
}
