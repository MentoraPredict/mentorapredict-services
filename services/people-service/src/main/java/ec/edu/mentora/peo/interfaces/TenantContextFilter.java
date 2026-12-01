package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.platform.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

public class TenantContextFilter extends OncePerRequestFilter {
  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
        || !authentication.isAuthenticated()) {
      chain.doFilter(request, response);
      return;
    }
    @Nullable String tenantClaim = jwtAuthentication.getToken().getClaimAsString("tid");
    if (tenantClaim == null || tenantClaim.isBlank()) {
      response.sendError(HttpServletResponse.SC_FORBIDDEN, "Institution context is required");
      return;
    }
    UUID tenantId;
    try {
      tenantId = UUID.fromString(tenantClaim);
    } catch (IllegalArgumentException invalidTenant) {
      response.sendError(HttpServletResponse.SC_FORBIDDEN, "Invalid institution context");
      return;
    }
    TenantContext.set(tenantId);
    try {
      chain.doFilter(request, response);
    } finally {
      TenantContext.clear();
    }
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return request.getRequestURI().startsWith(request.getContextPath() + "/actuator/");
  }
}
