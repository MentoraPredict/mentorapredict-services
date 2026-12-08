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
class SecurityConfiguration {

  @Bean
  SecurityFilterChain apiSecurity(
      HttpSecurity http, CheckSessionUseCase sessions, ReadInstallationUseCase installation) {
    JwtAuthenticationConverter authentication = new JwtAuthenticationConverter();
    authentication.setJwtGrantedAuthoritiesConverter(new InstitutionRoles(installation));
    return http
        // No cookies and no sessions: a browser cannot send the credentials by itself.
        .csrf(csrf -> csrf.disable())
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
