package ec.edu.mentora.aud.interfaces.security;

import ec.edu.mentora.platform.authorization.TokenStateProtection;
import ec.edu.mentora.platform.permission.PermissionEvaluator;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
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
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;

/**
 * Stateless API protected with bearer access tokens. Every route needs the role ADM of an
 * institution, or AUT for the breaches, and is closed to who was denied {@code aud.log.read}. A
 * route without a rule is denied.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AccessTokenSettings.class)
class SecurityConfiguration {
  private static final String READER_ROLE = "ADM";
  private static final String AUTHORITY_ROLE = "AUT";
  private static final Logger LOG = LoggerFactory.getLogger(SecurityConfiguration.class);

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
  SecurityFilterChain apiSecurity(
      HttpSecurity http,
      ObjectProvider<PermissionEvaluator> permissions,
      TokenStateProtection tokenState)
      throws Exception {
    JwtAuthenticationConverter authentication = new JwtAuthenticationConverter();
    authentication.setJwtGrantedAuthoritiesConverter(new InstitutionRoles());
    tokenState.protect(http);
    applyDenials(http, permissions.getIfAvailable());
    return http
        // A request with a bearer token is exempt: a browser never sends it by itself. Any other
        // one that changes something needs the value of a cookie repeated in a header.
        .csrf(csrf -> csrf.csrfTokenRepository(new CookieCsrfTokenRepository()))
        .sessionManagement(
            management -> management.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(SecurityConfiguration::routeRules)
        .oauth2ResourceServer(
            server ->
                server
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(authentication))
                    .accessDeniedHandler(new Denial()))
        .addFilterAfter(new TenantFilter(), AuthorizationFilter.class)
        .build();
  }

  private static void routeRules(
      AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry
          routes) {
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
            "/v1/anomaly-alerts",
            "/v1/access-reports")
        .hasRole(READER_ROLE)
        .requestMatchers(HttpMethod.GET, "/v1/breaches", "/v1/breaches/{breachId}")
        .hasAnyRole(READER_ROLE, AUTHORITY_ROLE)
        .requestMatchers(HttpMethod.POST, "/v1/breaches")
        .hasAnyRole(READER_ROLE, AUTHORITY_ROLE)
        .requestMatchers(HttpMethod.POST, "/v1/integrity-verifications")
        .hasRole(READER_ROLE)
        .anyRequest()
        .denyAll();
  }

  /**
   * A request with a bearer token is exempt from the protection against CSRF, which the resource
   * server arranges. So a request that protection refuses has no token: it is answered 401.
   */
  private static final class Denial implements AccessDeniedHandler {
    private final AccessDeniedHandler forbidden = new BearerTokenAccessDeniedHandler();
    private final AuthenticationEntryPoint unauthenticated =
        new BearerTokenAuthenticationEntryPoint();

    @Override
    public void handle(
        HttpServletRequest request, HttpServletResponse response, AccessDeniedException denied)
        throws IOException, ServletException {
      if (denied instanceof CsrfException) {
        unauthenticated.commence(
            request, response, new InsufficientAuthenticationException("No token", denied));
      } else {
        forbidden.handle(request, response, denied);
      }
    }
  }

  private static void applyDenials(HttpSecurity http, @Nullable PermissionEvaluator evaluator) {
    if (evaluator == null) {
      LOG.warn("Denials are not applied: mentora.permissions.identity-url is not set");
    } else {
      http.addFilterAfter(new DeniedPermissionFilter(evaluator), AuthorizationFilter.class);
    }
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
