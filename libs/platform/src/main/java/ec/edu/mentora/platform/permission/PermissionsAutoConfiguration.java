package ec.edu.mentora.platform.permission;

import ec.edu.mentora.platform.time.SystemClockProvider;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Creates the {@code permissions} bean only in a service that sets {@code
 * mentora.permissions.identity-url} and is an OAuth2 resource server. Every other service that
 * depends on this library gets nothing.
 */
@AutoConfiguration
@ConditionalOnClass(
    name = {
      "org.springframework.security.oauth2.jwt.Jwt",
      "org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken",
      "tools.jackson.databind.json.JsonMapper"
    })
@ConditionalOnProperty(name = "mentora.permissions.identity-url")
public final class PermissionsAutoConfiguration {

  private static final int MAXIMUM_CACHED_USERS = 5_000;

  @Bean
  @ConditionalOnMissingBean(PermissionEvaluator.class)
  PermissionEvaluator permissions(
      @Value("${mentora.permissions.identity-url}") String identityUrl) {
    return new CachedPermissionEvaluator(
        new IdentityPermissionsClient(identityUrl),
        PermissionsAutoConfiguration::currentCaller,
        new SystemClockProvider().clock(),
        MAXIMUM_CACHED_USERS);
  }

  /**
   * The user of the validated access token of this thread. Empty without authentication, and for a
   * token that does not name its institution and its user.
   */
  static Optional<CachedPermissionEvaluator.Caller> currentCaller() {
    if (SecurityContextHolder.getContext().getAuthentication()
            instanceof JwtAuthenticationToken authentication
        && authentication.isAuthenticated()) {
      Jwt token = authentication.getToken();
      if (token.getClaims().get("tid") instanceof String tenantId
          && token.getClaims().get("sub") instanceof String userId
          && !tenantId.isBlank()
          && !userId.isBlank()) {
        return Optional.of(
            new CachedPermissionEvaluator.Caller(
                String.valueOf(token.getClaims().get("iss")),
                tenantId,
                userId,
                token.getTokenValue()));
      }
    }
    return Optional.empty();
  }
}
