package ec.edu.mentora.attendance.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.Status;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class AutenticacionGrpcInterceptorTest {

  private static final Metadata.Key<String> AUTHORIZATION =
      Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
  private static final Metadata.Key<String> CORRELATION =
      Metadata.Key.of("x-correlation-id", Metadata.ASCII_STRING_MARSHALLER);

  private final JwtDecoder decoder = mock(JwtDecoder.class);
  private final AutenticacionGrpcInterceptor interceptor =
      new AutenticacionGrpcInterceptor(decoder);

  @SuppressWarnings("unchecked")
  private final ServerCall<Object, Object> call = mock(ServerCall.class);

  @SuppressWarnings("unchecked")
  private final ServerCallHandler<Object, Object> handler = mock(ServerCallHandler.class);

  @Test
  void aMissingTokenIsRejectedBeforeAnyUseCaseRuns() {
    interceptor.interceptCall(call, new Metadata(), handler);

    verify(call)
        .close(
            argThat(status -> status.getCode() == Status.Code.UNAUTHENTICATED),
            any(Metadata.class));
  }

  @Test
  void anInvalidTokenIsRejected() {
    when(decoder.decode("broken")).thenThrow(new IllegalArgumentException("bad token"));
    Metadata headers = headers("Bearer broken");

    interceptor.interceptCall(call, headers, handler);

    verify(call)
        .close(
            argThat(status -> status.getCode() == Status.Code.UNAUTHENTICATED),
            any(Metadata.class));
  }

  @Test
  void aValidTokenPublishesTheAuthenticationToTheUseCase() {
    Jwt jwt =
        Jwt.withTokenValue("token")
            .header("alg", "none")
            .subject("00000000-0000-4000-8000-000000000001")
            .issuedAt(Instant.parse("2026-11-30T12:00:00Z"))
            .expiresAt(Instant.parse("2026-11-30T13:00:00Z"))
            .build();
    when(decoder.decode("token")).thenReturn(jwt);
    when(handler.startCall(any(), any()))
        .thenAnswer(
            invocation -> {
              assertThat(ContextoSeguridadGrpc.autenticacion().getToken()).isSameAs(jwt);
              assertThat(ContextoSeguridadGrpc.CORRELACION.get()).isEqualTo("corr-1");
              return new ServerCall.Listener<>() {};
            });

    Metadata headers = headers("Bearer token");
    headers.put(CORRELATION, "corr-1");
    interceptor.interceptCall(call, headers, handler);

    verify(handler).startCall(any(), any());
  }

  private static Metadata headers(String authorization) {
    Metadata headers = new Metadata();
    headers.put(AUTHORIZATION, authorization);
    return headers;
  }
}
