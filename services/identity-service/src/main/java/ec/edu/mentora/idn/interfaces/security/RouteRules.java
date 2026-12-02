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
    "/v1/permissions", "/v1/roles", "/v1/users/{userId}/roles", "/v1/access-providers"
  };
  private static final String[] ADMINISTRATOR_POSTS = {
    "/v1/accounts", "/v1/roles", "/v1/users/{userId}/session-revocations", "/v1/access-providers"
  };
  private static final String[] EMERGENCY_ENTRY = {
    "/v1/institutions/*/emergency-sessions",
    "/v1/institutions/*/emergency-activations",
    "/v1/institutions/*/emergency-activations/confirmation"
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
        .requestMatchers(HttpMethod.PUT, "/v1/access-providers", "/v1/users/{userId}/roles/{role}")
        .hasRole("ADM")
        .requestMatchers(HttpMethod.DELETE, "/v1/users/{userId}/roles/{role}")
        .hasRole("ADM")
        // The login screen asks before anybody is identified, and the keys that verify tokens
        // are public: neither carries a token.
        .requestMatchers(HttpMethod.GET, "/v1/institutions/*/login-methods", "/oauth2/jwks")
        .permitAll()
        // How an emergency administrator gets a token, so these cannot ask for one.
        .requestMatchers(HttpMethod.POST, EMERGENCY_ENTRY)
        .permitAll()
        .anyRequest()
        .denyAll();
  }
}
