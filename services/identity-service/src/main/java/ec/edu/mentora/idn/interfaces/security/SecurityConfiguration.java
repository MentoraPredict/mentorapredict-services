package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.application.port.in.session.CheckSessionUseCase;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

/** Stateless API protected with bearer access tokens. */
@Configuration(proxyBeanMethods = false)
// The filter chain names each of its filters and what they need.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class SecurityConfiguration {

  @Bean
  SecurityFilterChain apiSecurity(
      HttpSecurity http,
      CheckSessionUseCase sessions,
      ReadInstallationUseCase installation,
      WebOrigins web) {
    JwtAuthenticationConverter authentication = new JwtAuthenticationConverter();
    authentication.setJwtGrantedAuthoritiesConverter(new InstitutionRoles(installation));
    return http
        // No server sessions, and routes with a token read it from a header a browser never sends
        // by itself. The only cookie renews a session of the web, and those routes ask for a header
        // of their own besides it.
        .csrf(csrf -> csrf.disable())
        .cors(cors -> cors.configurationSource(web.source()))
        .sessionManagement(
            management -> management.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(new RouteRules())
        .oauth2ResourceServer(
            server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(authentication)))
        .addFilterAfter(new TenantContextFilter(), AuthorizationFilter.class)
        .addFilterAfter(new RevokedSessionFilter(sessions), TenantContextFilter.class)
        .build();
  }
}
