package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.UUID;

/** Turns the one-time code of a sign-in with a provider into a session. */
public interface ExchangeSignInCodeUseCase {
  /**
   * The session, or a rejection that gives no reason. A code works once, even when the rest of the
   * request is wrong.
   *
   * @throws ServiceUnavailableException when the session cannot be opened
   */
  SessionResult execute(UUID institutionId, CodeExchange exchange);
}
