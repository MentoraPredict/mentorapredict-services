package ec.edu.mentora.aud.interfaces.security;

import jakarta.servlet.DispatcherType;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

/**
 * Stateless API protected with bearer access tokens. Every route needs the role ADM of an
 * institution until the services evaluate permissions such as {@code aud.log.read} (MPC-718). A
 * route without a rule is denied.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AccessTokenSettings.class)
class SecurityConfiguration {
  private static final String READER_ROLE = "ADM";

  @Bean
  JwtDecoder accessTokenDecoder(AccessTokenSettings settings) {
    JwtDecoder keycloak =
        settings.configured()
            ? decoder(settings.keysAddress(), settings.issuer(), settings.audience())
            : rejecting();
    if (!settings.identityConfigured()) {
      return keycloak;
    }
    JwtDecoder identity =
        decoder(settings.identityKeysAddress(), settings.identityIssuer(), settings.audience());
    return new TrustedIssuersDecoder(settings.identityIssuer(), identity, keycloak);
  }

  @Bean
  SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
    JwtAuthenticationConverter authentication = new JwtAuthenticationConverter();
    authentication.setJwtGrantedAuthoritiesConverter(new InstitutionRoles());
    return http
        // No server sessions and no cookies: routes read the token from a header.
        .csrf(csrf -> csrf.disable())
        .sessionManagement(
            management -> management.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            routes ->
                routes
                    .dispatcherTypeMatchers(DispatcherType.ERROR)
                    .permitAll()
                    .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info")
                    .permitAll()
                    // Only served with the dev profile; elsewhere these answer 404.
                    .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html")
                    .permitAll()
                    .requestMatchers("/swagger-ui/**")
                    .permitAll()
                    .requestMatchers(
                        HttpMethod.GET,
                        "/v1/audit-records",
                        "/v1/audit-records/{recordId}",
                        "/v1/integrity-checkpoints",
                        "/v1/anomaly-alerts")
                    .hasRole(READER_ROLE)
                    .requestMatchers(HttpMethod.POST, "/v1/integrity-verifications")
                    .hasRole(READER_ROLE)
                    .anyRequest()
                    .denyAll())
        .oauth2ResourceServer(
            server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(authentication)))
        .addFilterAfter(new TenantFilter(), AuthorizationFilter.class)
        .build();
  }

  /** The public keys are read on the first token, not at start. */
  private static JwtDecoder decoder(String keysAddress, String issuer, String audience) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withJwkSetUri(keysAddress).jwsAlgorithm(SignatureAlgorithm.RS256).build();
    decoder.setClaimSetConverter(new IssuedAtRequiredClaims());
    OAuth2TokenValidator<Jwt> standard =
        JwtValidators.createDefaultWithValidators(
            List.of(
                JwtValidators.createDefaultWithIssuer(issuer),
                audience(audience),
                // The default time check accepts a token without expiry.
                new JwtClaimValidator<Object>("exp", expiry -> expiry != null),
                new JwtClaimValidator<Object>("sub", subject -> subject != null)));
    decoder.setJwtValidator(standard);
    return decoder;
  }

  /** The service still starts, and every token of that issuer is rejected. */
  private static JwtDecoder rejecting() {
    return token -> {
      throw new BadJwtException("Access tokens are not configured");
    };
  }

  private static OAuth2TokenValidator<Jwt> audience(String expected) {
    OAuth2Error error = new OAuth2Error("invalid_token", "The token is not for this API", null);
    return token ->
        token.getAudience() != null && token.getAudience().contains(expected)
            ? OAuth2TokenValidatorResult.success()
            : OAuth2TokenValidatorResult.failure(error);
  }
}
