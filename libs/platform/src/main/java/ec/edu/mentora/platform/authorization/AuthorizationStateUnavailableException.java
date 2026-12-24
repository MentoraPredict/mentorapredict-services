package ec.edu.mentora.platform.authorization;

import org.jspecify.annotations.Nullable;

/** The authorization state cannot be read, so no token can be accepted. */
public final class AuthorizationStateUnavailableException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public AuthorizationStateUnavailableException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }
}
