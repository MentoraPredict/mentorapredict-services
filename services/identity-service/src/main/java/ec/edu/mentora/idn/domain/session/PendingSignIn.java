package ec.edu.mentora.idn.domain.session;

import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** A sign-in sent to the page of a provider, waiting for the person to come back. */
public record PendingSignIn(
    UUID methodId, SessionClient client, URI returnTo, CodeChallenge challenge, Instant expiresAt) {
  public PendingSignIn {
    Objects.requireNonNull(methodId, "methodId");
    Objects.requireNonNull(client, "client");
    Objects.requireNonNull(returnTo, "returnTo");
    Objects.requireNonNull(challenge, "challenge");
    Objects.requireNonNull(expiresAt, "expiresAt");
  }

  /** What the application gets once the person is recognised. */
  public SignInGrant grant(UUID userId, SessionSource source, Instant until) {
    return new SignInGrant(userId, client, challenge, source, until);
  }
}
