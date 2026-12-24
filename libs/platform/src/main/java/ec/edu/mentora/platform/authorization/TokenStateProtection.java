package ec.edu.mentora.platform.authorization;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Adds the checks of the authorization state contract to the security filter chain of a service.
 * Every chain that accepts access tokens calls {@link #protect}.
 */
public final class TokenStateProtection {
  private static final Logger LOG = LoggerFactory.getLogger(TokenStateProtection.class);

  private final TokenStateFilter.@Nullable Checks checks;

  private TokenStateProtection(TokenStateFilter.@Nullable Checks checks) {
    this.checks = checks;
  }

  static TokenStateProtection enabled(TokenStateFilter.Checks checks) {
    return new TokenStateProtection(checks);
  }

  /** Only for development and tests: tokens are then not checked against the stored state. */
  static TokenStateProtection disabled() {
    LOG.warn(
        "Revocations and the state of the institution are NOT checked: "
            + "mentora.authorization-state.enabled is false");
    return new TokenStateProtection(null);
  }

  /**
   * Protects every request of the chain that carries a token.
   *
   * @param publicRoutes routes that are called to get or give up a token and accept a stale one
   */
  public void protect(HttpSecurity http, RequestMatcher... publicRoutes) {
    if (checks != null) {
      http.addFilterBefore(new KeysUnavailableFilter(), BearerTokenAuthenticationFilter.class)
          .addFilterAfter(
              new TokenStateFilter(checks, List.of(publicRoutes)),
              BearerTokenAuthenticationFilter.class);
    }
  }
}
