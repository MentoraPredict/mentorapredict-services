package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.domain.session.PendingSignIn.CodeChallenge;
import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.idn.domain.session.SessionClient;
import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** What an application asks for when it sends somebody to sign in with a provider. */
public record RedirectSignInStart(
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
