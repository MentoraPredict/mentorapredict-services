package ec.edu.mentora.tenant.interfaces.security;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import ec.edu.mentora.platform.permission.PermissionEvaluator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Closes a route to who was denied its permission in identity-service. It goes after the role was
 * checked, and only takes away: when the denials cannot be known the route is closed. Only the
 * administrator routes ask: what any member reads, the module names and the parameter values, stays
 * open without identity-service.
 */
final class DeniedPermissionFilter extends OncePerRequestFilter {
  private static final Logger LOG = LoggerFactory.getLogger(DeniedPermissionFilter.class);
  private static final PathPatternRequestMatcher.Builder PATHS =
      PathPatternRequestMatcher.withDefaults();

  private static final List<Guard> GUARDS =
      List.of(
          guard(GET, "/v1/institution", "ten.institution.read"),
          guard(PATCH, "/v1/institution", "ten.institution.update"),
          guard(GET, "/v1/institution/history", "ten.institution.read"),
          guard(POST, "/v1/institution/history", "ten.institution.update"),
          guard(GET, "/v1/modules/*/history", "ten.module.read"),
          guard(POST, "/v1/modules/*/history", "ten.institution.update"),
          guard(GET, "/v1/module-settings", "ten.module.read"),
          guard(PUT, "/v1/modules/*", "ten.institution.update"),
          guard(PUT, "/v1/parameters/*", "ten.institution.update"),
          guard(GET, "/v1/parameters/*/history", "ten.institution.read"),
          guard(POST, "/v1/parameters/*/versions/*/archive", "ten.institution.update"));

  private final PermissionEvaluator permissions;

  DeniedPermissionFilter(PermissionEvaluator permissions) {
    this.permissions = permissions;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Optional<String> needed =
        GUARDS.stream()
            .filter(guard -> guard.route().matches(request))
            .map(Guard::permission)
            .findFirst();
    if (needed.isPresent() && permissions.denies(needed.get())) {
      LOG.warn("Access denied: reason=PERMISSION_DENIED_OR_UNKNOWN permission={}", needed.get());
      response.setStatus(HttpServletResponse.SC_FORBIDDEN);
      return;
    }
    chain.doFilter(request, response);
  }

  private static Guard guard(HttpMethod method, String path, String permission) {
    return new Guard(PATHS.matcher(method, path), permission);
  }

  private record Guard(PathPatternRequestMatcher route, String permission) {}
}
