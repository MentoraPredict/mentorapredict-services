package ec.edu.mentora.idn.interfaces.security;

import jakarta.servlet.DispatcherType;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;

/** Who can call each route. A route without a rule here is denied. */
final class RouteRules
    implements Customizer<
        AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry> {

  private static final String[] ADMINISTRATOR_READS = {
    "/v1/permissions",
    "/v1/roles",
    "/v1/users/{userId}/roles",
    "/v1/access-providers",
    "/v1/keycloak-configuration",
    "/v1/keycloak-configuration/history",
    "/v1/keycloak-accounts",
    "/v1/users",
    "/v1/users/{userId}/keycloak-account",
    "/v1/users/{userId}/history"
  };
  private static final String[] ADMINISTRATOR_POSTS = {
    "/v1/accounts",
    "/v1/administrative-accounts",
    "/v1/local-accounts",
    "/v1/roles",
    "/v1/users/{userId}/session-revocations",
    "/v1/access-providers",
    "/v1/keycloak-configuration/test",
    "/v1/keycloak-configuration/history",
    "/v1/users/{userId}/history"
  };
  private static final String[] ENTRY = {
    "/v1/emergency-sessions",
    "/v1/emergency-activations",
    "/v1/emergency-activations/confirmation",
    "/v1/sessions",
    "/v1/sessions/renewal",
    "/v1/sessions/closure",
    "/v1/redirect-sign-ins/sessions"
  };

  // The login screen asks before anybody is identified, the keys that verify tokens are public and
  // a browser goes to a provider and back: none of these carries a token.
  private static final String[] OPEN_READS = {
    "/v1/login-methods", "/oauth2/jwks", "/v1/redirect-sign-ins", "/v1/redirect-sign-ins/callback"
  };

  @Override
  public void customize(
      AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry
          routes) {
    routes
        .dispatcherTypeMatchers(DispatcherType.ERROR)
        .permitAll()
        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info")
        .permitAll()
        // Only served with the dev profile; elsewhere these answer 404.
        .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**")
        .permitAll()
        .requestMatchers(HttpMethod.GET, ADMINISTRATOR_READS)
        .hasRole("ADM")
        .requestMatchers(HttpMethod.POST, ADMINISTRATOR_POSTS)
        .hasRole("ADM")
        .requestMatchers(
            HttpMethod.PUT,
            "/v1/access-providers",
            "/v1/users/{userId}/roles/{role}",
            "/v1/keycloak-configuration",
            "/v1/users/{userId}/keycloak-account")
        .hasRole("ADM")
        .requestMatchers(
            HttpMethod.DELETE,
            "/v1/users/{userId}/roles/{role}",
            "/v1/keycloak-configuration",
            "/v1/users/{userId}/keycloak-account")
        .hasRole("ADM")
        .requestMatchers(HttpMethod.GET, OPEN_READS)
        .permitAll()
        // How somebody gets, renews and gives up a token, so these cannot ask for one: they check a
        // password or the token of a session instead.
        .requestMatchers(HttpMethod.POST, ENTRY)
        .permitAll()
        // Anybody signed in to this institution, whatever their roles.
        .requestMatchers(HttpMethod.POST, "/v1/password-changes")
        .hasAuthority(InstitutionRoles.MEMBER)
        .anyRequest()
        .denyAll();
  }
}
