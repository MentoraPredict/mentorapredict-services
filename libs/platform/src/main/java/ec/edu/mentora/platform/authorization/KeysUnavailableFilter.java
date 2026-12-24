package ec.edu.mentora.platform.authorization;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Answers 503 when a token cannot be verified because the keys of its issuer cannot be obtained.
 * Spring Security lets that failure out of the filter that reads the token, which would answer 500.
 */
final class KeysUnavailableFilter extends OncePerRequestFilter {
  private static final Logger LOG = LoggerFactory.getLogger(KeysUnavailableFilter.class);

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    try {
      chain.doFilter(request, response);
    } catch (AuthenticationServiceException unavailable) {
      LOG.warn("Refused: {}", TokenRefusal.KEYS_UNAVAILABLE, unavailable);
      Refusals.write(response, TokenRefusal.KEYS_UNAVAILABLE);
    }
  }
}
