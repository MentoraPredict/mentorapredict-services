package ec.edu.mentora.aud.interfaces.security;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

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
 * checked, and only takes away: when the denials cannot be known the route is closed. Reading the
 * trail and checking its integrity both need {@code aud.log.read}.
 */
final class DeniedPermissionFilter extends OncePerRequestFilter {

  private static final Logger LOG = LoggerFactory.getLogger(DeniedPermissionFilter.class);
  private static final String READ_LOG = "aud.log.read";

  private static final PathPatternRequestMatcher.Builder PATHS =
      PathPatternRequestMatcher.withDefaults();

  private static final List<PathPatternRequestMatcher> ROUTES =
      List.of(
          route(GET, "/v1/audit-records"),
          route(GET, "/v1/audit-records/{recordId}"),
          route(GET, "/v1/integrity-checkpoints"),
          route(GET, "/v1/anomaly-alerts"),
          route(GET, "/v1/access-reports"),
          route(GET, "/v1/breaches"),
          route(GET, "/v1/breaches/{breachId}"),
          route(POST, "/v1/breaches"),
          route(POST, "/v1/integrity-verifications"));

  private final PermissionEvaluator permissions;

  DeniedPermissionFilter(PermissionEvaluator permissions) {
    this.permissions = permissions;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Optional<PathPatternRequestMatcher> guarded =
        ROUTES.stream().filter(route -> route.matches(request)).findFirst();
    if (guarded.isPresent() && permissions.denies(READ_LOG)) {
      LOG.warn("Access denied: reason=PERMISSION_DENIED_OR_UNKNOWN permission={}", READ_LOG);
      response.setStatus(HttpServletResponse.SC_FORBIDDEN);
      return;
    }
    chain.doFilter(request, response);
  }

  private static PathPatternRequestMatcher route(HttpMethod method, String path) {
    return PATHS.matcher(method, path);
  }
}
