package ec.edu.mentora.peo.infrastructure.academia;

import ec.edu.mentora.contracts.academic.v1.AcademicServiceGrpc;
import ec.edu.mentora.peo.application.port.out.AcademiaPort;
import io.grpc.CallCredentials;
import io.grpc.ClientInterceptor;
import io.grpc.ManagedChannel;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import java.io.File;
import javax.net.ssl.SSLException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** No credential provider is supplied until the inter-service delegation contract is approved. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "peo.academia.grpc.enabled", havingValue = "true")
class ConfiguracionAcademiaGrpc {
  @Bean(destroyMethod = "shutdown")
  ManagedChannel academiaChannel(
      @Value("${peo.academia.grpc.host}") String host,
      @Value("${peo.academia.grpc.port}") int port,
      @Value("${peo.academia.grpc.ca-certificate}") String caCertificate,
      @Qualifier("academiaLocalInterceptor") ObjectProvider<ClientInterceptor> localInterceptor)
      throws SSLException {
    if (host.isBlank() || port < 1 || port > 65535 || caCertificate.isBlank()) {
      throw new IllegalArgumentException("Invalid ACA TLS endpoint configuration");
    }
    var builder =
        NettyChannelBuilder.forAddress(host, port)
            .sslContext(GrpcSslContexts.forClient().trustManager(new File(caCertificate)).build());
    localInterceptor.ifAvailable(builder::intercept);
    return builder.build();
  }

  @Bean
  AcademiaPort academiaPort(
      ManagedChannel academiaChannel,
      @Qualifier("academiaCredentials") CallCredentials academiaCredentials,
      @Value("${peo.academia.grpc.deadline-ms}") long deadlineMillis) {
    return new AcademiaGrpcAdapter(
        AcademicServiceGrpc.newBlockingStub(academiaChannel)
            .withCallCredentials(academiaCredentials),
        deadlineMillis);
  }
}
