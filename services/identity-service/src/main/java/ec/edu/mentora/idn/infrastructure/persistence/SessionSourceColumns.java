package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.session.SessionSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Objects;

/** The columns {@code method} and {@code authentication_methods}, which keep a session source. */
final class SessionSourceColumns {
  private static final String SEPARATOR = " ";

  private SessionSourceColumns() {}

  static String methods(SessionSource source) {
    return String.join(SEPARATOR, source.authenticationMethods());
  }

  static SessionSource read(ResultSet row) throws SQLException {
    return new SessionSource(
        ProviderKind.valueOf(Objects.requireNonNull(row.getString("method"))),
        Arrays.asList(
            Objects.requireNonNull(row.getString("authentication_methods")).split(SEPARATOR, -1)));
  }
}
