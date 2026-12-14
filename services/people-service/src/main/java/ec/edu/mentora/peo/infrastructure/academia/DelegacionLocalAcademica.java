package ec.edu.mentora.peo.infrastructure.academia;

import ec.edu.mentora.platform.tenant.TenantContext;
import io.grpc.CallCredentials;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.SecurityLevel;
import io.grpc.Status;
import java.util.UUID;
import java.util.concurrent.Executor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Local-only user-token delegation; never a service identity or production policy. */
@Configuration(proxyBeanMethods = false)
@Profile("local-synthetic & !prod & !qa")
@ConditionalOnProperty(name = "peo.academia.local-delegation.enabled", havingValue = "true")
class DelegacionLocalAcademica {
  private static final Metadata.Key<String> AUTH =
      Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

  @Bean("academiaCredentials")
  CallCredentials academiaCredentials() {
    return new CallCredentials() {
      @Override
      public void applyRequestMetadata(
          RequestInfo info, Executor executor, MetadataApplier applier) {
        if (info.getSecurityLevel() != SecurityLevel.PRIVACY_AND_INTEGRITY) {
          applier.fail(Status.UNAUTHENTICATED);
          return;
        }
        applier.apply(new Metadata());
      }
    };
  }

  @Bean("academiaLocalInterceptor")
  ClientInterceptor academiaLocalInterceptor() {
    return new ClientInterceptor() {
      @Override
      public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
          MethodDescriptor<ReqT, RespT> method, CallOptions options, Channel next) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt) || !jwt.isAuthenticated()) {
          throw Status.UNAUTHENTICATED.asRuntimeException();
        }
        try {
          UUID tokenTenant = UUID.fromString(jwt.getToken().getClaimAsString("tid"));
          if (!tokenTenant.equals(TenantContext.require())) {
            throw Status.UNAUTHENTICATED.asRuntimeException();
          }
        } catch (IllegalArgumentException | IllegalStateException error) {
          throw Status.UNAUTHENTICATED.asRuntimeException();
        }
        String token = jwt.getToken().getTokenValue();
        return new ForwardingClientCall.SimpleForwardingClientCall<>(
            next.newCall(method, options)) {
          @Override
          public void start(ClientCall.Listener<RespT> listener, Metadata headers) {
            headers.discardAll(AUTH);
            headers.put(AUTH, "Bearer " + token);
            super.start(listener, headers);
          }
        };
      }
    };
  }
}
