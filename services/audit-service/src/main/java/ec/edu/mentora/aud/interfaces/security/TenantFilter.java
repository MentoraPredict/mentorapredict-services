package ec.edu.mentora.aud.interfaces.security;

import ec.edu.mentora.platform.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Puts the institution of the token in the context of the request, so the data layer reads and
 * writes only that institution. It is never read from the request itself. The context is cleared
 * when the request ends, because threads are reused.
 */
final class TenantFilter extends OncePerRequestFilter {

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication instanceof JwtAuthenticationToken token) {
      InstitutionRoles.institution(token.getToken()).ifPresent(TenantContext::set);
    }
    try {
      chain.doFilter(request, response);
    } finally {
      TenantContext.clear();
    }
  }
}
