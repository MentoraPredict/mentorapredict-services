package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import java.util.Objects;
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

  /** A one-time code and the proof that the application presenting it is the one that started. */
  record CodeExchange(String code, String codeVerifier, SessionClient client) {
    public CodeExchange {
      Objects.requireNonNull(code, "code");
      Objects.requireNonNull(codeVerifier, "codeVerifier");
      Objects.requireNonNull(client, "client");
    }

    /** Both values are credentials, so they are never printed. */
    @Override
    public String toString() {
      return "CodeExchange[client=" + client + "]";
    }
  }
}
