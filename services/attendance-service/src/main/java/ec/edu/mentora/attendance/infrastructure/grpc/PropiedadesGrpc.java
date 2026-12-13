package ec.edu.mentora.attendance.infrastructure.grpc;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Internal gRPC listener of attendance-service.
 *
 * <p>The service has no public REST API: classroom-service publishes the REST facade and calls this
 * listener over the private network. Tests and single-process profiles can disable the listener.
 */
@ConfigurationProperties("att.grpc")
public record PropiedadesGrpc(
    @DefaultValue("true") boolean enabled, @DefaultValue("9095") int port) {

  public PropiedadesGrpc {
    if (port < 1 || port > 65535) {
      throw new IllegalArgumentException("The gRPC port is out of range");
    }
  }
}
