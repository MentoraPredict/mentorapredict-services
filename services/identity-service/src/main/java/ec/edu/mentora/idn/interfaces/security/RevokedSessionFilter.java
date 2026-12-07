package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.session.CheckSessionUseCase;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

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
}
