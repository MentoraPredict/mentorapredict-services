package ec.edu.mentora.idn.application.port.out.session;

import java.util.Objects;

/**
 * Makes the random values that renew sessions or work once during a sign-in, and the hash they are
 * stored as.
 */
public interface RefreshTokenPort {

  RefreshToken next();

  String hashOf(String token);

  /** A new token and its hash. */
  record RefreshToken(String value, String hash) {
    public RefreshToken {
      Objects.requireNonNull(value, "value");
      Objects.requireNonNull(hash, "hash");
    }

    /** The token is a credential, so it is never printed. */
    @Override
    public String toString() {
      return "RefreshToken[redacted]";
    }
  }
}
