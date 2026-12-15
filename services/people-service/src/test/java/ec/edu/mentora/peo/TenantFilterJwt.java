package ec.edu.mentora.peo;

import java.util.List;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Creates synthetic authentication states for tenant-filter tests. */
final class TenantFilterJwt {
  private TenantFilterJwt() {}

  static void authenticated(String tenant) {
    SecurityContextHolder.getContext()
        .setAuthentication(new JwtAuthenticationToken(jwt(tenant), List.of()));
  }

  static void unauthenticated(String tenant) {
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt(tenant)));
  }

  static void clear() {
    SecurityContextHolder.clearContext();
  }

  private static Jwt jwt(String tenant) {
    return Jwt.withTokenValue("synthetic").header("alg", "none").claim("tid", tenant).build();
  }
}
