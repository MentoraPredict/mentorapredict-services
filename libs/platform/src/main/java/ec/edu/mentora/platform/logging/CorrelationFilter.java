package ec.edu.mentora.platform.logging;

import ec.edu.mentora.platform.correlation.CorrelationContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives each request its correlation id: the valid one it arrives with, or a new one. It runs
 * before everything else, so refused requests have one too.
 */
public final class CorrelationFilter extends OncePerRequestFilter {

  static final String CORRELATION_KEY = "correlationId";

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String received = request.getHeader(CorrelationContext.HEADER);
    String correlationId =
        received != null && CorrelationContext.isValid(received)
            ? received
            : UUID.randomUUID().toString();
    response.setHeader(CorrelationContext.HEADER, correlationId);
    CorrelationContext.set(correlationId);
    MDC.put(CORRELATION_KEY, correlationId);
    try {
      chain.doFilter(request, response);
    } finally {
      MDC.remove(CORRELATION_KEY);
      CorrelationContext.clear();
    }
  }

  /**
   * Adds the institution and the user of the access token to the logging context. It runs after
   * Spring Security, which is who validates the token.
   */
  static final class Caller extends OncePerRequestFilter {

    static final String TENANT_KEY = "tenantId";
    static final String ACTOR_KEY = "actorId";

    private static final Pattern UUID_TEXT =
        Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    @Override
    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
      if (SecurityContextHolder.getContext().getAuthentication()
          instanceof JwtAuthenticationToken authentication) {
        put(TENANT_KEY, authentication.getToken().getClaims().get("tid"));
        put(ACTOR_KEY, authentication.getToken().getClaims().get("sub"));
      }
      try {
        chain.doFilter(request, response);
      } finally {
        MDC.remove(TENANT_KEY);
        MDC.remove(ACTOR_KEY);
      }
    }

    /** Only identifiers: anything else in a claim could be personal data or forge a log line. */
    private static void put(String key, @Nullable Object claim) {
      if (claim instanceof String text && UUID_TEXT.matcher(text).matches()) {
        MDC.put(key, text);
      }
    }
  }
}
