package ec.edu.mentora.classroom.infrastructure.grpc;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Location and deadline of the internal attendance gRPC listener. */
@ConfigurationProperties("aul.attendance.grpc")
public record PropiedadesAsistenciaGrpc(
    @DefaultValue("localhost") String host,
    @DefaultValue("9095") int port,
    @DefaultValue("5000") long deadlineMs) {

  public PropiedadesAsistenciaGrpc {
    if (port < 1 || port > 65535) {
      throw new IllegalArgumentException("The attendance gRPC port is out of range");
    }
    if (deadlineMs < 1) {
      throw new IllegalArgumentException("The attendance gRPC deadline must be positive");
    }
  }
}
