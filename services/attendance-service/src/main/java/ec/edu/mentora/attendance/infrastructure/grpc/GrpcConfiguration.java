package ec.edu.mentora.attendance.infrastructure.grpc;

import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the internal gRPC listener. The server starts only when {@code att.grpc.enabled} is on. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropiedadesGrpc.class)
class GrpcConfiguration {

  @Bean(destroyMethod = "")
  Server attendanceGrpcServer(
      PropiedadesGrpc properties,
      AttendanceGrpcService service,
      AutenticacionGrpcInterceptor interceptor) {
    return NettyServerBuilder.forPort(properties.port())
        .addService(ServerInterceptors.intercept(service, interceptor))
        .build();
  }

  @Bean
  GrpcServerLifecycle attendanceGrpcServerLifecycle(Server server, PropiedadesGrpc properties) {
    return new GrpcServerLifecycle(server, properties.enabled());
  }
}
