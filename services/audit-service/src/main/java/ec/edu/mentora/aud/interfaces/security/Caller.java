package ec.edu.mentora.aud.interfaces.security;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

/** Who is calling, from the token that was already validated. */
public final class Caller {
  private Caller() {}

  /** The user of the token. A token whose subject is not a UUID cannot be audited: refused. */
  public static UUID id() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication instanceof JwtAuthenticationToken token) {
      return InstitutionRoles.user(token.getToken())
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
    throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
  }
}
