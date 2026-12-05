package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.application.port.out.token.IssuedAccessToken;
import ec.edu.mentora.idn.domain.session.SessionClient;
import java.time.Instant;
import java.util.Objects;

/**
 * What an application receives to use a session: an access token and the token that renews it,
 * which stops working at the given moment unless it is used before.
 */
public record IssuedSession(
    IssuedAccessToken accessToken,
    String refreshToken,
    Instant refreshExpiresAt,
    SessionClient client) {

  public IssuedSession {
    Objects.requireNonNull(accessToken, "accessToken");
    Objects.requireNonNull(refreshToken, "refreshToken");
    Objects.requireNonNull(refreshExpiresAt, "refreshExpiresAt");
    Objects.requireNonNull(client, "client");
  }

  /** The tokens are credentials, so they are never printed. */
  @Override
  public String toString() {
    return "IssuedSession[client=" + client + ", refreshExpiresAt=" + refreshExpiresAt + "]";
  }
}
