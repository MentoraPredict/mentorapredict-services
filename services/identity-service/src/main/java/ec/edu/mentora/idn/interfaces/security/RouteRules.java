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
        .requestMatchers(HttpMethod.POST, "/v1/accounts")
        .hasRole("ADM")
        .requestMatchers(HttpMethod.GET, "/v1/permissions", "/v1/roles", "/v1/users/{userId}/roles")
        .hasRole("ADM")
        .requestMatchers(HttpMethod.PUT, "/v1/users/{userId}/roles/{role}")
        .hasRole("ADM")
        .requestMatchers(HttpMethod.DELETE, "/v1/users/{userId}/roles/{role}")
        .hasRole("ADM")
        .requestMatchers(HttpMethod.POST, "/v1/roles")
        .hasRole("ADM")
        .requestMatchers(HttpMethod.POST, "/v1/users/{userId}/session-revocations")
        .hasRole("ADM")
        .requestMatchers(HttpMethod.GET, "/v1/access-providers")
        .hasRole("ADM")
        .requestMatchers(HttpMethod.POST, "/v1/access-providers")
        .hasRole("ADM")
        .requestMatchers(HttpMethod.PUT, "/v1/access-providers")
        .hasRole("ADM")
        // The login screen asks before anybody is identified, and the keys that verify tokens
        // are public: neither carries a token.
        .requestMatchers(HttpMethod.GET, "/v1/institutions/*/login-methods", "/oauth2/jwks")
        .permitAll()
        .anyRequest()
        .denyAll();
  }
}
