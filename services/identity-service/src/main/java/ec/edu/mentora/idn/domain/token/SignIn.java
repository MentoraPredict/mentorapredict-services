package ec.edu.mentora.idn.domain.token;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * How a person got a session: its identifier, the connector that authenticated them, the methods
 * used and the client that asked.
 */
public record SignIn(UUID sessionId, String identityProvider, List<String> methods, String client) {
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
