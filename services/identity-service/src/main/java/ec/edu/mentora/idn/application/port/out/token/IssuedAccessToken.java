package ec.edu.mentora.idn.application.port.out.token;

import java.time.Instant;
import java.util.Objects;

/** A signed access token and the moment it stops being valid. */
public record IssuedAccessToken(String value, Instant expiresAt) {
  public IssuedAccessToken {
    Objects.requireNonNull(value, "value");
    Objects.requireNonNull(expiresAt, "expiresAt");
  }

  /** The token is a credential, so it is never printed. */
  @Override
  public String toString() {
    return "IssuedAccessToken[value=redacted, expiresAt=" + expiresAt + "]";
  }
}
