package ec.edu.mentora.tenant.interfaces.security;

import ec.edu.mentora.platform.authorization.TokenStateProtection;
import ec.edu.mentora.platform.permission.PermissionEvaluator;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.in.ReadInstitutionIdUseCase;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.web.filter.OncePerRequestFilter;

/** Stateless API protected with bearer access tokens. */
@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

  private static final Logger LOG = LoggerFactory.getLogger(SecurityConfiguration.class);

  @Bean
  SecurityFilterChain apiSecurity(
      HttpSecurity http,
      ReadInstitutionIdUseCase institution,
      ObjectProvider<PermissionEvaluator> permissions,
      TokenStateProtection tokenState) {
    JwtAuthenticationConverter authentication = new JwtAuthenticationConverter();
    authentication.setJwtGrantedAuthoritiesConverter(new InstitutionRoles(institution));
    tokenState.protect(http);
    PermissionEvaluator evaluator = permissions.getIfAvailable();
    if (evaluator == null) {
      LOG.warn("Denials are not applied: mentora.permissions.identity-url is not set");
    } else {
      http.addFilterAfter(new DeniedPermissionFilter(evaluator), AuthorizationFilter.class);
    }
    return http
        // A request with a bearer token is exempt: a browser never sends it by itself. Any other
        // one that changes something needs the value of a cookie repeated in a header.
        .csrf(csrf -> csrf.csrfTokenRepository(new CookieCsrfTokenRepository()))
        .sessionManagement(
            management -> management.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(new RouteRules())
        .oauth2ResourceServer(
            server ->
                server
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(authentication))
                    .accessDeniedHandler(new Denial()))
        .addFilterAfter(new TenantContextFilter(), AuthorizationFilter.class)
        .build();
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

  /** Who can call each route. A route without a rule here is denied. */
  private static final class RouteRules
      implements Customizer<
          AuthorizeHttpRequestsConfigurer<HttpSecurity>
              .AuthorizationManagerRequestMatcherRegistry> {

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
          .requestMatchers(HttpMethod.GET, "/v1/institution")
          .hasRole("ADM")
          .requestMatchers(HttpMethod.PATCH, "/v1/institution")
          .hasRole("ADM")
          .requestMatchers("/v1/institution/history", "/v1/modules/*/history")
          .hasRole("ADM")
          // The names of the active modules: anybody of the institution, whatever their roles.
          .requestMatchers(HttpMethod.GET, "/v1/modules")
          .hasAuthority(InstitutionRoles.MEMBER)
          .requestMatchers(HttpMethod.GET, "/v1/module-settings")
          .hasRole("ADM")
          .requestMatchers(HttpMethod.PUT, "/v1/modules/*")
          .hasRole("ADM")
          // The value of a parameter is read by the services of the institution, so any member can.
          .requestMatchers(HttpMethod.GET, "/v1/parameters", "/v1/parameters/*")
          .hasAuthority(InstitutionRoles.MEMBER)
          .requestMatchers(HttpMethod.GET, "/v1/parameters/*/history")
          .hasRole("ADM")
          .requestMatchers(HttpMethod.PUT, "/v1/parameters/*")
          .hasRole("ADM")
          .requestMatchers(HttpMethod.POST, "/v1/parameters/*/versions/*/archive")
          .hasRole("ADM")
          .anyRequest()
          .denyAll();
    }
  }

  /**
   * Sets the institution of an authorized request from its validated token, and clears it
   * afterwards. Headers and parameters sent by the client are never read.
   */
  private static final class TenantContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
      try {
        if (SecurityContextHolder.getContext().getAuthentication()
            instanceof JwtAuthenticationToken authentication) {
          InstitutionClaim.of(authentication.getToken()).ifPresent(TenantContext::set);
        }
        chain.doFilter(request, response);
      } finally {
        TenantContext.clear();
      }
    }
  }

  /**
   * Turns the {@code roles} claim into authorities. Institution roles only count when the token
   * names the institution of this installation: a valid token of another one grants nothing, and
   * neither does any token while that identifier is not known. Platform roles grant nothing here. A
   * token of the institution always has the {@link #MEMBER} authority, even without roles.
   */
  static final class InstitutionRoles implements Converter<Jwt, Collection<GrantedAuthority>> {
    /** Not a role: it has no {@code ROLE_} prefix, so no claim can name it. */
    static final String MEMBER = "INSTITUTION_MEMBER";

    private static final String PLATFORM_PREFIX = "PLT_";

    private final ReadInstitutionIdUseCase institution;

    InstitutionRoles(ReadInstitutionIdUseCase institution) {
      this.institution = institution;
    }

    @Override
    public Collection<GrantedAuthority> convert(Jwt token) {
      if (!isOfThisInstallation(token)) {
        return List.of();
      }
      List<?> roles =
          token.getClaims().get("roles") instanceof List<?> claimed ? claimed : List.of();
      return Stream.concat(
              Stream.of(MEMBER),
              roles.stream()
                  .filter(String.class::isInstance)
                  .map(String.class::cast)
                  .filter(role -> !role.startsWith(PLATFORM_PREFIX))
                  .map(role -> "ROLE_" + role))
          .<GrantedAuthority>map(SimpleGrantedAuthority::new)
          .toList();
    }

    private boolean isOfThisInstallation(Jwt token) {
      Optional<UUID> claimed = InstitutionClaim.of(token);
      if (claimed.isEmpty()) {
        return false;
      }
      try {
        return claimed.get().equals(institution.institutionId());
      } catch (ServiceUnavailableException unavailable) {
        return false;
      }
    }
  }

  /** The institution of a validated access token: its {@code tid} claim. */
  static final class InstitutionClaim {
    /** The same lower case form that the realm accepts for the user attribute. */
    private static final Pattern UUID_TEXT =
        Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private InstitutionClaim() {}

    /** Empty unless the claim is a single text with a UUID. */
    static Optional<UUID> of(Jwt token) {
      return token.getClaims().get("tid") instanceof String text
              && UUID_TEXT.matcher(text).matches()
          ? Optional.of(UUID.fromString(text))
          : Optional.empty();
    }
  }
}
