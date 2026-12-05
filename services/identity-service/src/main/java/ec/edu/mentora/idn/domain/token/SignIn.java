package ec.edu.mentora.idn.domain.token;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * How a person got a session: its identifier, the connector that authenticated them, the methods
 * used and the client that asked.
 */
public record SignIn(UUID sessionId, String identityProvider, List<String> methods, String client) {
  /** A sign-in with the password identity-service keeps. */
  public static SignIn ownPassword(UUID sessionId, String client) {
    return new SignIn(sessionId, "propio", List.of("pwd"), client);
  }

  public SignIn {
    Objects.requireNonNull(sessionId, "sessionId");
    if (identityProvider.isBlank() || client.isBlank()) {
      throw new IllegalArgumentException("A sign-in names its provider and its client");
    }
    methods = List.copyOf(methods);
    if (methods.isEmpty()) {
      throw new IllegalArgumentException("A sign-in used at least one method");
    }
  }
}
