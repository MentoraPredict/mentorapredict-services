package ec.edu.mentora.platform.authorization;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Refuses a validated token whose claims or stored state do not allow it. It runs right after the
 * token was read and before any authorization rule. A request without a token passes: the rules of
 * the service decide about it. Nothing is cached, so a revocation applies to the next request.
 */
final class TokenStateFilter extends OncePerRequestFilter {
  private static final Logger LOG = LoggerFactory.getLogger(TokenStateFilter.class);

  private final Checks checks;
  private final List<RequestMatcher> publicRoutes;

  TokenStateFilter(Checks checks, List<RequestMatcher> publicRoutes) {
    this.checks = checks;
    this.publicRoutes = List.copyOf(publicRoutes);
  }

  /** What every filter of a service checks a token against. */
  record Checks(
      AuthorizationStateStore store, String audience, Duration longestLifetime, Clock clock) {}

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return publicRoutes.stream().anyMatch(route -> route.matches(request));
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (SecurityContextHolder.getContext().getAuthentication()
        instanceof JwtAuthenticationToken authentication) {
      CheckedToken token = null;
      try {
        token =
            CheckedToken.of(
                authentication.getToken().getTokenValue(),
                checks.audience(),
                checks.longestLifetime(),
                checks.clock().instant());
        checks
            .store()
            .read(token.institutionId(), token.subject(), token.sessionId())
            .require(token);
      } catch (RefusedTokenException refused) {
        refuse(response, refused.refusal(), token);
        return;
      } catch (AuthorizationStateUnavailableException unavailable) {
        LOG.warn("The authorization state could not be read", unavailable);
        refuse(response, TokenRefusal.STATE_UNAVAILABLE, token);
        return;
      }
    }
    chain.doFilter(request, response);
  }

  /** The reason and what identifies the token; never the token, keys or personal data. */
  private static void refuse(
      HttpServletResponse response,
      TokenRefusal refusal,
      @org.jspecify.annotations.Nullable CheckedToken token)
      throws IOException {
    SecurityContextHolder.clearContext();
    if (token == null) {
      LOG.info("Refused: {}", refusal);
    } else {
      LOG.info(
          "Refused: {} tid={} kid={} jti={}",
          refusal,
          token.institutionId(),
          plain(token.keyId()),
          plain(token.tokenId()));
    }
    Refusals.write(response, refusal);
  }

  private static String plain(String value) {
    return value.replaceAll("[^A-Za-z0-9._:-]", "_");
  }
}
