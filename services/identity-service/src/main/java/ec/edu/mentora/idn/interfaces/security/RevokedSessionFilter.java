package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.session.CheckSessionUseCase;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Rejects a valid token whose sessions were ended after it was issued. Each request reads the
 * revocation, so it applies at once; when it cannot be read the request is not served.
 */
final class RevokedSessionFilter extends OncePerRequestFilter {
  private final RequestRevocation revocation;

  RevokedSessionFilter(CheckSessionUseCase sessions) {
    this.revocation = new RequestRevocation(sessions);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    boolean revoked;
    try {
      revoked = revocation.applies();
    } catch (ServiceUnavailableException unavailable) {
      response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
      return;
    }
    if (revoked) {
      response.setHeader("WWW-Authenticate", "Bearer error=\"invalid_token\"");
      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
      return;
    }
    chain.doFilter(request, response);
  }

  /** Tells whether the token of the current request belongs to sessions that were ended. */
  private static final class RequestRevocation {
    private final CheckSessionUseCase sessions;

    RequestRevocation(CheckSessionUseCase sessions) {
      this.sessions = sessions;
    }

    /**
     * False for a request without a token or without an institution, which has nothing to revoke.
     *
     * @throws ServiceUnavailableException when the revocations cannot be read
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
      return sessions.isRevoked(institutionId, userId, token.getIssuedAt(), sessionOf(token));
    }

    /** Sessions of identity-service are identified by a UUID: any other one is not among them. */
    private static @Nullable UUID sessionOf(Jwt token) {
      try {
        return token.getClaims().get("sid") instanceof String text ? UUID.fromString(text) : null;
      } catch (IllegalArgumentException notOurs) {
        return null;
      }
    }
  }
}
