package ec.edu.mentora.attendance.infrastructure.grpc;

import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Validates the bearer token forwarded by classroom-service.
 *
 * <p>ATT never trusts a {@code X-Tenant-Id} header or a request field: the institution, the actor
 * and the roles are derived from the validated JWT. A missing, malformed, expired or wrong-audience
 * token is rejected with {@code UNAUTHENTICATED} before any use case runs.
 */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Component
class AutenticacionGrpcInterceptor implements ServerInterceptor {

  private static final Metadata.Key<String> AUTHORIZATION =
      Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
  private static final Metadata.Key<String> CORRELATION =
      Metadata.Key.of("x-correlation-id", Metadata.ASCII_STRING_MARSHALLER);
  private static final String PREFIX = "Bearer ";

  private final JwtDecoder decoder;

  AutenticacionGrpcInterceptor(JwtDecoder decoder) {
    this.decoder = decoder;
  }

  @Override
  public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
      ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
    String header = headers.get(AUTHORIZATION);
    if (header == null || !header.startsWith(PREFIX)) {
      return rechazar(call, "A bearer token is required");
    }
    try {
      Jwt jwt = decoder.decode(header.substring(PREFIX.length()).trim());
      JwtAuthenticationToken authentication = new JwtAuthenticationToken(jwt);
      Context context =
          Context.current().withValue(ContextoSeguridadGrpc.AUTENTICACION, authentication);
      String correlation = headers.get(CORRELATION);
      if (correlation != null && !correlation.isBlank()) {
        context = context.withValue(ContextoSeguridadGrpc.CORRELACION, correlation);
      }
      return Contexts.interceptCall(context, call, headers, next);
    } catch (RuntimeException exception) {
      return rechazar(call, "The bearer token is not valid for attendance-service");
    }
  }

  private static <ReqT, RespT> ServerCall.Listener<ReqT> rechazar(
      ServerCall<ReqT, RespT> call, String description) {
    call.close(Status.UNAUTHENTICATED.withDescription(description), new Metadata());
    return new ServerCall.Listener<>() {};
  }
}
