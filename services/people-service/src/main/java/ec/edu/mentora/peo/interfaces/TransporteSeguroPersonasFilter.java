package ec.edu.mentora.peo.interfaces;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/** Reject plaintext candidate requests before authentication or request-body parsing. */
final class TransporteSeguroPersonasFilter extends OncePerRequestFilter {
  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String ruta = request.getRequestURI().substring(request.getContextPath().length());
    if ((ruta.equals("/v2/personas")
            || ruta.startsWith("/v2/personas/")
            || ruta.equals("/v1/academico")
            || ruta.startsWith("/v1/academico/"))
        && !request.isSecure()) {
      response.sendError(HttpServletResponse.SC_FORBIDDEN);
      return;
    }
    chain.doFilter(request, response);
  }
}
