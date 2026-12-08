package ec.edu.mentora.idn.domain.token;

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
}
