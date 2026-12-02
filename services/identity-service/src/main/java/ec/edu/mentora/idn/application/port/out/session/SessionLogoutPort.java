package ec.edu.mentora.idn.application.port.out.session;

import java.util.UUID;

/** Closes the sessions of a user in the identity provider, so they cannot be renewed. */
public interface SessionLogoutPort {

  /**
   * Closes every session of the user.
   *
   * @throws IllegalStateException when the identity provider does not confirm it
   */
  void endSessions(UUID userId);
}
