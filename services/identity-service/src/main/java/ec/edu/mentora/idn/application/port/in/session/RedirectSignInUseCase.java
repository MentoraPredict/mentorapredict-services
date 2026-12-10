package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.idn.domain.session.PendingSignIn.CodeChallenge;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** The sign-in on the page of a provider: sending the person there and receiving them back. */
public interface RedirectSignInUseCase {

  /**
   * Starts a sign-in on the page of a provider. Where to send the person, or empty when the method
   * is not offered this way or the application may not be returned to.
   *
   * @throws ServiceUnavailableException when it is not configured or cannot be stored
   */
  Optional<URI> begin(UUID institutionId, RedirectSignInStart start);

  /**
   * Receives the person back from the provider. Where to send the person: the application, with a
   * one-time code or with {@code error=access_denied}. Empty when no sign-in is waiting for that
   * answer, so there is nowhere to send them.
   *
   * @throws ServiceUnavailableException when the provider or the storage cannot answer
   */
  Optional<URI> complete(UUID institutionId, RedirectAnswer answer);

  /** What an application asks for when it sends somebody to sign in with a provider. */
  record RedirectSignInStart(
      UUID methodId, SessionClient client, URI returnTo, CodeChallenge challenge) {
    public RedirectSignInStart {
      Objects.requireNonNull(methodId, "methodId");
      Objects.requireNonNull(client, "client");
      Objects.requireNonNull(returnTo, "returnTo");
      Objects.requireNonNull(challenge, "challenge");
    }

    /** The sign-in as it waits for the person to come back. */
    public PendingSignIn pendingUntil(Instant moment) {
      return new PendingSignIn(methodId, client, returnTo, challenge, moment);
    }
  }

  /**
   * What the person brought back from the provider and the address they came from. The parameters
   * carry one-time codes, so they are never printed.
   */
  record RedirectAnswer(String state, Map<String, String> parameters, String address) {
    public RedirectAnswer {
      Objects.requireNonNull(state, "state");
      parameters = Map.copyOf(parameters);
      Objects.requireNonNull(address, "address");
    }

    @Override
    public String toString() {
      return "RedirectAnswer[redacted]";
    }
  }
}
