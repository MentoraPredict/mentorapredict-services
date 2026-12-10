package ec.edu.mentora.idn.domain.session;

import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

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

  /**
   * The PKCE challenge an application sends when it starts a sign-in (RFC 7636, method S256). Only
   * the application that holds the matching verifier can turn the one-time code into a session.
   */
  public record CodeChallenge(String value) {
    private static final Pattern CHALLENGE = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final Pattern VERIFIER = Pattern.compile("[A-Za-z0-9._~-]{43,128}");

    public CodeChallenge {
      if (!CHALLENGE.matcher(value).matches()) {
        throw new IllegalArgumentException("Invalid code challenge");
      }
    }

    public boolean provenBy(String verifier) {
      return VERIFIER.matcher(verifier).matches()
          && MessageDigest.isEqual(
              digest(verifier).getBytes(StandardCharsets.US_ASCII),
              value.getBytes(StandardCharsets.US_ASCII));
    }

    private static String digest(String verifier) {
      try {
        byte[] hash =
            MessageDigest.getInstance("SHA-256")
                .digest(verifier.getBytes(StandardCharsets.US_ASCII));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
      } catch (NoSuchAlgorithmException impossible) {
        throw new IllegalStateException("SHA-256 is not available", impossible);
      }
    }
  }
}
