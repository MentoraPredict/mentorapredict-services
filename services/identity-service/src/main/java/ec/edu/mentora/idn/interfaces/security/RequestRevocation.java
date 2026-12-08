package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.application.port.in.session.CheckSessionUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Tells whether the token of the current request belongs to sessions that were ended. */
final class RequestRevocation {
  private final CheckSessionUseCase sessions;

  RequestRevocation(CheckSessionUseCase sessions) {
    this.sessions = sessions;
  }

  /**
   * False for a request without a token or without an institution, which has nothing to revoke.
   *
   * @throws IllegalStateException when the revocations cannot be read
   */
  boolean applies() {
    Optional<UUID> institution = TenantContext.current();
    if (institution.isPresent()
        && SecurityContextHolder.getContext().getAuthentication()
            instanceof JwtAuthenticationToken authentication) {
      return isRevoked(institution.get(), authentication.getToken());
    }
    return false;
  }

  private boolean isRevoked(UUID institutionId, Jwt token) {
    String subject = token.getSubject();
    if (subject == null) {
      return true;
    }
    UUID userId;
    try {
      userId = UUID.fromString(subject);
    } catch (IllegalArgumentException notAnAccount) {
      // Accounts are identified by a UUID: without one the revocations cannot be checked.
      return true;
    }
    return sessions.isRevoked(institutionId, userId, token.getIssuedAt());
  }
}
