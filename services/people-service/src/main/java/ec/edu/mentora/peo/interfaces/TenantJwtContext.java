package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Resolves the institution claim only from an authenticated security context. */
final class TenantJwtContext {
  private TenantJwtContext() {}

  static boolean begin() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken jwt)
        || !authentication.isAuthenticated()) {
      return false;
    }
    @Nullable String claim = jwt.getToken().getClaimAsString("tid");
    if (claim == null || claim.isBlank()) {
      throw new IllegalArgumentException("Institution context is required");
    }
    try {
      TenantContext.set(UUID.fromString(claim));
      return true;
    } catch (IllegalArgumentException invalid) {
      throw new IllegalArgumentException("Invalid institution context", invalid);
    }
  }
}
