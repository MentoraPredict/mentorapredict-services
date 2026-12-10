package ec.edu.mentora.idn.domain.token;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * What an access token says: who, in which institution, with which roles and how they signed in. It
 * carries no personal data, and an institution token never carries platform roles.
 */
public record AccessGrant(UUID institutionId, UUID userId, Set<String> roles, SignIn signIn) {

  /** An emergency administrator administers its institution, and the token says how it got in. */
  public static AccessGrant emergency(UUID institutionId, UUID accountId, UUID sessionId) {
    SignIn signIn = new SignIn(sessionId, "emergency", List.of("pwd", "otp"), "emergency");
    return new AccessGrant(institutionId, accountId, Set.of("ADM"), signIn);
  }

  public AccessGrant {
    Objects.requireNonNull(institutionId, "institutionId");
    Objects.requireNonNull(userId, "userId");
    Objects.requireNonNull(signIn, "signIn");
    roles = Set.copyOf(roles);
    if (roles.stream().anyMatch(role -> role.startsWith("PLT_"))) {
      throw new IllegalArgumentException("An institution token carries no platform roles");
    }
  }

  /** A signed access token and the moment it stops being valid. */
  public record IssuedAccessToken(String value, Instant expiresAt) {
    public IssuedAccessToken {
      Objects.requireNonNull(value, "value");
      Objects.requireNonNull(expiresAt, "expiresAt");
    }

    /** The token is a credential, so it is never printed. */
    @Override
    public String toString() {
      return "IssuedAccessToken[value=redacted, expiresAt=" + expiresAt + "]";
    }
  }

  /**
   * How a person got a session: its identifier, the connector that authenticated them, the methods
   * used and the client that asked.
   */
  public record SignIn(
      UUID sessionId, String identityProvider, List<String> methods, String client) {
    public SignIn {
      Objects.requireNonNull(sessionId, "sessionId");
      if (identityProvider.isBlank() || client.isBlank()) {
        throw new IllegalArgumentException("A sign-in names its provider and its client");
      }
      methods = List.copyOf(methods);
      if (methods.isEmpty()) {
        throw new IllegalArgumentException("A sign-in used at least one method");
      }
    }
  }

  /**
   * The public part of a key that signs access tokens. The modulus and the exponent are in the
   * base64url form of RFC 7518.
   */
  public record VerificationKey(String keyId, String modulus, String exponent) {}
}
