package ec.edu.mentora.assignment.infrastructure.security;

import ec.edu.mentora.platform.correlation.CorrelationContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Puts the correlation identifier of the request in the context and echoes it in the response. The
 * same value reaches the outbox of every event produced by the request.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class CorrelationIdFilter extends OncePerRequestFilter {

  static final String HEADER = "X-Correlation-Id";

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String correlationId = request.getHeader(HEADER);
    String value =
        correlationId == null || correlationId.isBlank()
            ? UUID.randomUUID().toString()
            : correlationId.trim();
    CorrelationContext.set(value);
    response.setHeader(HEADER, value);
    try {
      chain.doFilter(request, response);
    } finally {
      CorrelationContext.clear();
    }
  }
}
