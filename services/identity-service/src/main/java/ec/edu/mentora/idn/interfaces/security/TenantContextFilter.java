package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.platform.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Sets the institution of an authorized request from its validated token, and clears it afterwards.
 * Headers and parameters sent by the client are never read.
 */
final class TenantContextFilter extends OncePerRequestFilter {

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    try {
      if (SecurityContextHolder.getContext().getAuthentication()
          instanceof JwtAuthenticationToken authentication) {
        InstitutionClaim.of(authentication.getToken()).ifPresent(TenantContext::set);
      }
      chain.doFilter(request, response);
    } finally {
      TenantContext.clear();
    }
  }
}
