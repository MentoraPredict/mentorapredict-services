package ec.edu.mentora.idn.interfaces.security;

import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.PermissionDenialUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * The routes of the administrator, each with the permission it needs. The role {@code ADM} opens
 * them, and a denial of the permission closes that one for the person it was denied to.
 */
final class AdministratorRoutes {

  /** A route and the permission of the matrix that it exercises. */
  record Route(HttpMethod method, String path, String permission) {}

  static final List<Route> ALL =
      List.of(
          new Route(GET, "/v1/permissions", "idn.role.read"),
          new Route(GET, "/v1/roles", "idn.role.read"),
          new Route(POST, "/v1/roles", "idn.role.create"),
          new Route(PUT, "/v1/roles/{roleId}", "idn.role.update"),
          new Route(DELETE, "/v1/roles/{roleId}", "idn.role.delete"),
          new Route(GET, "/v1/users/{userId}/roles", "idn.role-assignment.read"),
          new Route(PUT, "/v1/users/{userId}/roles/{role}", "idn.role-assignment.create"),
          new Route(DELETE, "/v1/users/{userId}/roles/{role}", "idn.role-assignment.delete"),
          new Route(GET, "/v1/users/{userId}/permissions", "idn.grant.read"),
          new Route(PUT, "/v1/users/{userId}/permissions/grants/{permission}", "idn.grant.create"),
          new Route(PUT, "/v1/users/{userId}/permissions/denials/{permission}", "idn.grant.create"),
          new Route(
              DELETE, "/v1/users/{userId}/permissions/grants/{permission}", "idn.grant.delete"),
          new Route(
              DELETE, "/v1/users/{userId}/permissions/denials/{permission}", "idn.grant.delete"),
          new Route(GET, "/v1/access-providers", "idn.access-method.read"),
          new Route(POST, "/v1/access-providers", "idn.access-method.create"),
          new Route(PUT, "/v1/access-providers", "idn.access-method.update"),
          new Route(GET, "/v1/access-providers/{providerId}/history", "idn.access-method.read"),
          new Route(POST, "/v1/access-providers/{providerId}/history", "idn.access-method.update"),
          new Route(GET, "/v1/keycloak-configuration", "idn.access-method.read"),
          new Route(PUT, "/v1/keycloak-configuration", "idn.access-method.update"),
          new Route(DELETE, "/v1/keycloak-configuration", "idn.access-method.delete"),
          new Route(POST, "/v1/keycloak-configuration/test", "idn.access-method.update"),
          new Route(GET, "/v1/keycloak-configuration/history", "idn.access-method.read"),
          new Route(POST, "/v1/keycloak-configuration/history", "idn.access-method.update"),
          new Route(GET, "/v1/keycloak-accounts", "idn.account.read"),
          new Route(GET, "/v1/users", "idn.account.read"),
          new Route(PATCH, "/v1/users/{userId}", "idn.account.update"),
          new Route(GET, "/v1/users/{userId}/keycloak-account", "idn.account.read"),
          new Route(PUT, "/v1/users/{userId}/keycloak-account", "idn.account.update"),
          new Route(DELETE, "/v1/users/{userId}/keycloak-account", "idn.account.update"),
          new Route(POST, "/v1/accounts", "idn.account.create"),
          new Route(POST, "/v1/administrative-accounts", "idn.account.create"),
          new Route(POST, "/v1/local-accounts", "idn.account.create"),
          new Route(POST, "/v1/users/{userId}/session-revocations", "idn.session.revoke"),
          new Route(GET, "/v1/users/{userId}/history", "idn.history.read"),
          new Route(POST, "/v1/users/{userId}/history", "idn.history.create"));

  private AdministratorRoutes() {}

  /**
   * Refuses the administrator a route whose permission is denied to them. It goes after the role
   * was checked; when the denials cannot be read the request is not served.
   */
  static final class DeniedPermissionFilter extends OncePerRequestFilter {
    private static final Logger LOG = LoggerFactory.getLogger(DeniedPermissionFilter.class);
    private final PermissionDenialUseCase denials;
    private final List<Guard> guards;

    DeniedPermissionFilter(PermissionDenialUseCase denials) {
      this.denials = denials;
      PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
      this.guards =
          ALL.stream()
              .map(
                  route ->
                      new Guard(paths.matcher(route.method(), route.path()), route.permission()))
              .toList();
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
      Optional<String> needed =
          guards.stream()
              .filter(guard -> guard.matcher().matches(request))
              .map(Guard::permission)
              .findFirst();
      if (needed.isPresent() && refused(needed.get(), response)) {
        return;
      }
      chain.doFilter(request, response);
    }

    /** Writes the refusal when the permission is denied or that cannot be known. */
    private boolean refused(String permission, HttpServletResponse response) {
      Optional<UUID> institution = TenantContext.current();
      if (institution.isEmpty()
          || !(SecurityContextHolder.getContext().getAuthentication()
              instanceof JwtAuthenticationToken authentication)) {
        return false;
      }
      // The revocations were checked before, which only lets a subject that is a UUID through.
      UUID subject = UUID.fromString(authentication.getToken().getSubject());
      try {
        if (!denials.isDenied(institution.get(), subject, permission)) {
          return false;
        }
      } catch (ServiceUnavailableException unavailable) {
        LOG.warn("Request refused, denials cannot be read: {}", unavailable.getMessage());
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        return true;
      }
      LOG.warn(
          "Access denied: reason=PERMISSION_DENIED permission={} actorId={}", permission, subject);
      response.setStatus(HttpServletResponse.SC_FORBIDDEN);
      return true;
    }

    private record Guard(PathPatternRequestMatcher matcher, String permission) {}
  }
}
