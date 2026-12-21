package ec.edu.mentora.classroom.infrastructure.grpc;

import io.grpc.ManagedChannelBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the private gRPC channel to attendance-service through Eureka, with a host fallback. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropiedadesAsistenciaGrpc.class)
class AsistenciaGrpcConfiguration {

  @Bean(destroyMethod = "close")
  CanalesAsistenciaGrpc canalesAsistenciaGrpc(
      ObjectProvider<DiscoveryClient> descubrimiento, PropiedadesAsistenciaGrpc properties) {
    return new CanalesAsistenciaGrpc(
        descubrimiento,
        properties,
        (host, puerto) -> ManagedChannelBuilder.forAddress(host, puerto).usePlaintext().build());
  }

  @Bean
  AsistenciaGrpcClient asistenciaGrpcClient(
      CanalesAsistenciaGrpc canales, PropiedadesAsistenciaGrpc properties) {
    return new AsistenciaGrpcClient(canales, properties);
  }
}
