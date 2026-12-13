package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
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
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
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
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/** Stateless API protected with bearer access tokens. */
@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

  // Why CSRF is off is said where it is turned off.
  @Bean
  SecurityFilterChain apiSecurity(
      HttpSecurity http,
      SessionRevocationUseCase sessions,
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
            server ->
                server
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(authentication))
                    .accessDeniedHandler(new LoggedDenial()))
        .addFilterAfter(new TenantContextFilter(), AuthorizationFilter.class)
        .addFilterAfter(new RevokedSessionFilter(sessions), TenantContextFilter.class)
        .build();
  }

  /**
   * Rejects a valid token whose sessions were ended after it was issued. Each request reads the
   * revocation, so it applies at once; when it cannot be read the request is not served.
   */
  private static final class RevokedSessionFilter extends OncePerRequestFilter {
    private static final Logger LOG = LoggerFactory.getLogger(RevokedSessionFilter.class);
    private final RequestRevocation revocation;

    RevokedSessionFilter(SessionRevocationUseCase sessions) {
      this.revocation = new RequestRevocation(sessions);
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
      boolean revoked;
      try {
        revoked = revocation.applies();
      } catch (ServiceUnavailableException unavailable) {
        LOG.warn("Request refused, revocations cannot be read: {}", unavailable.getMessage());
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        return;
      }
      if (revoked) {
        LOG.info("Access denied: reason=SESSION_ENDED actorId={}", LoggedDenial.actorId());
        response.setHeader("WWW-Authenticate", "Bearer error=\"invalid_token\"");
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        return;
      }
      chain.doFilter(request, response);
    }

    /** Tells whether the token of the current request belongs to sessions that were ended. */
    private static final class RequestRevocation {
      private final SessionRevocationUseCase sessions;

      RequestRevocation(SessionRevocationUseCase sessions) {
        this.sessions = sessions;
      }

      /**
       * False for a request without a token or without an institution, which has nothing to revoke.
       *
       * @throws ServiceUnavailableException when the revocations cannot be read
       */
      boolean applies() {
        Optional<UUID> institution = TenantContext.current();
        if (institution.isPresent()
            && SecurityContextHolder.getContext().getAuthentication()
                instanceof JwtAuthenticationToken authentication) {
          return isRevoked(institution.get(), authentication.getToken());
        }
        return false;
      }

      private boolean isRevoked(UUID institutionId, Jwt token) {
        String subject = token.getSubject();
        if (subject == null) {
          return true;
        }
        UUID userId;
        try {
          userId = UUID.fromString(subject);
        } catch (IllegalArgumentException notAnAccount) {
          // Accounts are identified by a UUID: without one the revocations cannot be checked.
          return true;
        }
        return sessions.isRevoked(institutionId, userId, token.getIssuedAt(), sessionOf(token));
      }

      /** Sessions of identity-service are identified by a UUID: any other one is not among them. */
      private static @Nullable UUID sessionOf(Jwt token) {
        try {
          return token.getClaims().get("sid") instanceof String text ? UUID.fromString(text) : null;
        } catch (IllegalArgumentException notOurs) {
          return null;
        }
      }
    }
  }

  /**
   * Writes down the requests of a valid token that may not call a route, and answers them as a
   * resource server does. A request without a valid token is not written: tokens expire all the
   * time.
   */
  private static final class LoggedDenial implements AccessDeniedHandler {
    private static final Logger LOG = LoggerFactory.getLogger(LoggedDenial.class);
    private static final int MAX_PATH_LENGTH = 200;

    private final AccessDeniedHandler answer = new BearerTokenAccessDeniedHandler();

    @Override
    public void handle(
        HttpServletRequest request, HttpServletResponse response, AccessDeniedException denied)
        throws IOException, ServletException {
      LOG.warn(
          "Access denied: reason=MISSING_AUTHORITY method={} path={} actorId={}",
          request.getMethod(),
          printable(request.getRequestURI()),
          actorId());
      answer.handle(request, response, denied);
    }

    /** The account of the token, or unknown when its subject is not one. */
    static String actorId() {
      if (SecurityContextHolder.getContext().getAuthentication()
          instanceof JwtAuthenticationToken authentication) {
        String subject = authentication.getToken().getSubject();
        if (subject != null && InstitutionClaim.UUID_TEXT.matcher(subject).matches()) {
          return subject;
        }
      }
      return "unknown";
    }

    /** The path is what the client sent, so only plain characters of a bounded length are kept. */
    private static String printable(String path) {
      String plain = path.replaceAll("[^A-Za-z0-9/_.~-]", "?");
      return plain.length() <= MAX_PATH_LENGTH ? plain : plain.substring(0, MAX_PATH_LENGTH);
    }
  }

  /** Who can call each route. A route without a rule here is denied. */
  private static final class RouteRules
      implements Customizer<
          AuthorizeHttpRequestsConfigurer<HttpSecurity>
              .AuthorizationManagerRequestMatcherRegistry> {

    private static final String[] ADMINISTRATOR_READS = {
      "/v1/permissions",
      "/v1/roles",
      "/v1/users/{userId}/roles",
      "/v1/users/{userId}/permissions",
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

    // The login screen asks before anybody is identified, the keys that verify tokens are public
    // and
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
              "/v1/users/{userId}/permissions/grants/{permission}",
              "/v1/users/{userId}/permissions/denials/{permission}",
              "/v1/keycloak-configuration",
              "/v1/users/{userId}/keycloak-account")
          .hasRole("ADM")
          .requestMatchers(
              HttpMethod.DELETE,
              "/v1/users/{userId}/roles/{role}",
              "/v1/users/{userId}/permissions/grants/{permission}",
              "/v1/users/{userId}/permissions/denials/{permission}",
              "/v1/keycloak-configuration",
              "/v1/users/{userId}/keycloak-account")
          .hasRole("ADM")
          .requestMatchers(HttpMethod.GET, OPEN_READS)
          .permitAll()
          // How somebody gets, renews and gives up a token, so these cannot ask for one: they check
          // a
          // password or the token of a session instead.
          .requestMatchers(HttpMethod.POST, ENTRY)
          .permitAll()
          // Anybody signed in to this institution, whatever their roles.
          .requestMatchers(HttpMethod.POST, "/v1/password-changes")
          .hasAuthority(InstitutionRoles.MEMBER)
          .requestMatchers(HttpMethod.GET, "/v1/me/permissions")
          .hasAuthority(InstitutionRoles.MEMBER)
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
   * neither does any token while that identifier cannot be read. Platform roles grant nothing here:
   * the service has no platform routes.
   */
  static final class InstitutionRoles implements Converter<Jwt, Collection<GrantedAuthority>> {
    /** Held by every valid token of the institution, with roles or without them. */
    static final String MEMBER = "INSTITUTION_MEMBER";

    private static final String PLATFORM_PREFIX = "PLT_";

    private final ReadInstallationUseCase installation;

    InstitutionRoles(ReadInstallationUseCase installation) {
      this.installation = installation;
    }

    @Override
    public Collection<GrantedAuthority> convert(Jwt token) {
      if (!isOfThisInstallation(token)) {
        return List.of();
      }
      List<?> roles =
          token.getClaims().get("roles") instanceof List<?> claimed ? claimed : List.of();
      Stream<String> granted =
          roles.stream()
              .filter(String.class::isInstance)
              .map(String.class::cast)
              .filter(role -> !role.startsWith(PLATFORM_PREFIX))
              .map(role -> "ROLE_" + role);
      return Stream.concat(Stream.of(MEMBER), granted)
          .<GrantedAuthority>map(SimpleGrantedAuthority::new)
          .toList();
    }

    private boolean isOfThisInstallation(Jwt token) {
      Optional<UUID> institution = InstitutionClaim.of(token);
      if (institution.isEmpty()) {
        return false;
      }
      try {
        return institution.get().equals(installation.institutionId());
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
