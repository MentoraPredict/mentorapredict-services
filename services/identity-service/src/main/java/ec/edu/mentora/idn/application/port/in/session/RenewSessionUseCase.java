package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.domain.session.SessionClient;
import java.util.UUID;

/** Exchanges the token of a session for new ones. */
public interface RenewSessionUseCase {

  /**
   * Each token serves once: presenting a used one ends the session. A token only serves the kind of
   * application it was given to.
   */
  SessionResult execute(UUID institutionId, String refreshToken, SessionClient client);
}
