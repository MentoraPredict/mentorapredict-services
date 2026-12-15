package ec.edu.mentora.tenant.interfaces.rest;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** The person who made the request, from the subject of the validated token. */
final class SignedInUser {
  private SignedInUser() {}

  /** Null when there is no token or its subject is not an identifier, as with some Keycloak ids. */
  static @Nullable UUID id() {
    if (SecurityContextHolder.getContext().getAuthentication()
        instanceof JwtAuthenticationToken authentication) {
      String subject = authentication.getToken().getSubject();
      if (subject != null) {
        try {
          return UUID.fromString(subject);
        } catch (IllegalArgumentException notAnAccount) {
          return null;
        }
      }
    }
    return null;
  }
}
