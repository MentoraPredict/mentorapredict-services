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
        // Provisional rule for the future route that creates accounts (MPC-87).
        .requestMatchers(HttpMethod.POST, "/v1/accounts")
        .hasRole("ADM")
        .anyRequest()
        .denyAll();
  }
}
