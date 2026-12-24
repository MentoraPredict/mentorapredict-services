package ec.edu.mentora.platform.authorization;

import java.util.UUID;

/** Reads what is kept about a token. */
public interface AuthorizationStateStore {

  /**
   * Reads every value about one token at once.
   *
   * @throws AuthorizationStateUnavailableException when the store cannot be read
   */
  AuthorizationState read(UUID institutionId, UUID subject, String sessionId);
}
