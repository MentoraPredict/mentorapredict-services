package ec.edu.mentora.peo.infrastructure.academia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.platform.tenant.TenantContext;
import io.grpc.CallCredentials;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.SecurityLevel;
import io.grpc.Status;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class DelegacionLocalAcademicaTest {
  private static final Metadata.Key<String> AUTH =
      Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

  @AfterEach
  void limpiar() {
    SecurityContextHolder.clearContext();
    TenantContext.clear();
  }

  @Test
  void delegaSoloElJwtDelTenantAutenticado() {
    UUID tenant = UUID.randomUUID();
    Jwt jwt =
        Jwt.withTokenValue("jwt-sintetico")
            .header("alg", "RS256")
            .subject(UUID.randomUUID().toString())
            .claim("tid", tenant.toString())
            .build();
    SecurityContextHolder.getContext()
        .setAuthentication(
            new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_ADM"))));
    TenantContext.set(tenant);
    Channel channel = mock(Channel.class);
    @SuppressWarnings("unchecked")
    ClientCall<String, String> call = mock(ClientCall.class);
    @SuppressWarnings("unchecked")
    MethodDescriptor<String, String> method = mock(MethodDescriptor.class);
    when(channel.newCall(method, CallOptions.DEFAULT)).thenReturn(call);
    var interceptor = new DelegacionLocalAcademica().academiaLocalInterceptor();
    var forwarded = interceptor.interceptCall(method, CallOptions.DEFAULT, channel);
    Metadata headers = new Metadata();
    headers.put(AUTH, "Bearer reemplazar");
    forwarded.start(new ClientCall.Listener<>() {}, headers);
    assertThat(headers.get(AUTH)).isEqualTo("Bearer jwt-sintetico");
    TenantContext.set(UUID.randomUUID());
    assertThatThrownBy(() -> interceptor.interceptCall(method, CallOptions.DEFAULT, channel))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.UNAUTHENTICATED));
    SecurityContextHolder.clearContext();
    assertThatThrownBy(() -> interceptor.interceptCall(method, CallOptions.DEFAULT, channel))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.UNAUTHENTICATED));
  }

  @Test
  void credencialesExigenCanalCifrado() {
    CallCredentials.RequestInfo info = mock(CallCredentials.RequestInfo.class);
    CallCredentials.MetadataApplier applier = mock(CallCredentials.MetadataApplier.class);
    when(info.getSecurityLevel()).thenReturn(SecurityLevel.NONE);
    new DelegacionLocalAcademica()
        .academiaCredentials()
        .applyRequestMetadata(info, Runnable::run, applier);
    verify(applier).fail(any(Status.class));
  }
}
