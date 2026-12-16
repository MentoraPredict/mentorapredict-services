package ec.edu.mentora.idn.interfaces.rest;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Who sends the current request, as their validated access token says. */
@Component
public class SignedInUser {

  private final String ownIssuer;

  SignedInUser(@Value("${mentora.token-issuer.issuer:}") String ownIssuer) {
    this.ownIssuer = ownIssuer;
  }

  /**
   * True when identity-service signed the token, so {@link #id()} is the user. A token of Keycloak
   * names its account there.
   */
  public boolean signedByThisService() {
    return !ownIssuer.isBlank()
        && SecurityContextHolder.getContext().getAuthentication()
            instanceof JwtAuthenticationToken authentication
        && ownIssuer.equals(value(authentication.getToken(), "iss"));
  }

  /** The institution of the request. */
  public UUID institutionId() {
    return TenantContext.require();
  }

  public UUID id() {
    return identifier("sub").orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
  }

  /** Null when the session is not one identity-service can recognise. */
  public @Nullable UUID sessionId() {
    return identifier("sid").orElse(null);
  }

  private static Optional<UUID> identifier(String claim) {
    if (SecurityContextHolder.getContext().getAuthentication()
            instanceof JwtAuthenticationToken authentication
        && value(authentication.getToken(), claim) instanceof String text) {
      try {
        return Optional.of(UUID.fromString(text));
      } catch (IllegalArgumentException notAnIdentifier) {
        return Optional.empty();
      }
    }
    return Optional.empty();
  }

  private static @Nullable Object value(Jwt token, String claim) {
    return token.getClaims().get(claim);
  }
}
