package ec.edu.mentora.platform.authorization;

import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * Creates the {@link TokenStateProtection} of a resource server. The checks are on unless {@code
 * mentora.authorization-state.enabled} is {@code false}. Without the classes it needs no bean is
 * created, and a service that asks for it does not start.
 */
@AutoConfiguration
@ConditionalOnClass(
    name = {
      "org.springframework.security.config.annotation.web.builders.HttpSecurity",
      "org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter",
      "io.lettuce.core.RedisClient"
    })
public class AuthorizationStateAutoConfiguration {
  private static final String PREFIX = "mentora.authorization-state";

  @Bean(destroyMethod = "close")
  @ConditionalOnMissingBean(AuthorizationStateStore.class)
  @ConditionalOnProperty(prefix = PREFIX, name = "enabled", matchIfMissing = true)
  ValkeyAuthorizationStateStore authorizationStateStore(
      @Value("${mentora.authorization-state.valkey-url:redis://localhost:6380}") String url) {
    return ValkeyAuthorizationStateStore.to(url);
  }

  @Bean
  TokenStateProtection tokenStateProtection(
      @Value("${mentora.authorization-state.enabled:true}") boolean enabled,
      @Value("${mentora.authorization-state.audience:mentora-api}") String audience,
      @Value("${mentora.authorization-state.max-token-lifetime-seconds:300}") long lifetime,
      ObjectProvider<AuthorizationStateStore> store) {
    return enabled
        ? TokenStateProtection.enabled(
            new TokenStateFilter.Checks(
                store.getObject(), audience, Duration.ofSeconds(lifetime), Clock.systemUTC()))
        : TokenStateProtection.disabled();
  }
}
