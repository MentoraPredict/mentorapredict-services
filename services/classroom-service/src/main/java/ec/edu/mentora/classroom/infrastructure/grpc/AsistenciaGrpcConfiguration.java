package ec.edu.mentora.classroom.infrastructure.grpc;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the private gRPC channel to attendance-service. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropiedadesAsistenciaGrpc.class)
class AsistenciaGrpcConfiguration {

  @Bean(destroyMethod = "shutdownNow")
  ManagedChannel asistenciaChannel(PropiedadesAsistenciaGrpc properties) {
    return ManagedChannelBuilder.forAddress(properties.host(), properties.port())
        .usePlaintext()
        .build();
  }

  @Bean
  AsistenciaGrpcClient asistenciaGrpcClient(
      ManagedChannel asistenciaChannel, PropiedadesAsistenciaGrpc properties) {
    return new AsistenciaGrpcClient(asistenciaChannel, properties);
  }
}
