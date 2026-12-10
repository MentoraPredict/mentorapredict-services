package ec.edu.mentora.attendance.infrastructure.grpc;

import ec.edu.mentora.platform.correlation.CorrelationContext;
import io.grpc.Context;
import java.util.Optional;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Carries the validated token of one gRPC call without trusting a request field.
 *
 * <p>The interceptor attaches the authentication to the gRPC {@link Context}, which follows the
 * call across threads, and the service methods publish it to the Spring {@code SecurityContext}
 * only while the use case runs. The institution and the roles therefore always come from the token.
 */
final class ContextoSeguridadGrpc {

  static final Context.Key<JwtAuthenticationToken> AUTENTICACION =
      Context.key("mentora-attendance-authentication");
  static final Context.Key<String> CORRELACION = Context.key("mentora-attendance-correlation");

  private ContextoSeguridadGrpc() {}

  static JwtAuthenticationToken autenticacion() {
    JwtAuthenticationToken token = AUTENTICACION.get();
    if (token == null) {
      throw new SecurityException("The gRPC call has no authenticated token");
    }
    return token;
  }

  /**
   * Sets the Spring security context and the correlation of the call for the duration of the use
   * case, then always restores the previous values.
   */
  static <T> T conAutenticacion(java.util.function.Supplier<T> trabajo) {
    JwtAuthenticationToken token = autenticacion();
    SecurityContextHolder.getContext().setAuthentication(token);
    Optional<String> anterior = CorrelationContext.current();
    String correlacion = CORRELACION.get();
    boolean aplicada = correlacion != null && !correlacion.isBlank();
    if (aplicada) {
      CorrelationContext.set(correlacion);
    }
    try {
      return trabajo.get();
    } finally {
      if (aplicada) {
        if (anterior.isPresent()) {
          CorrelationContext.set(anterior.get());
        } else {
          CorrelationContext.clear();
        }
      }
      SecurityContextHolder.clearContext();
    }
  }
}
