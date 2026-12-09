package ec.edu.mentora.idn.domain.session;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** What a one-time sign-in code stands for until the application exchanges it. */
public record SignInGrant(
    UUID userId,
    SessionClient client,
    CodeChallenge challenge,
    SessionSource source,
    Instant expiresAt) {
  public SignInGrant {
    Objects.requireNonNull(userId, "userId");
    Objects.requireNonNull(client, "client");
    Objects.requireNonNull(challenge, "challenge");
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(expiresAt, "expiresAt");
  }
}
