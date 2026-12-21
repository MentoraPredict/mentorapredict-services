package ec.edu.mentora.attendance.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

class RegistroEurekaGrpcTest {

  record InstanciaEureka(Map<String, String> metadataMap) {}

  @Test
  void publishesTheDefaultGrpcEndpointAsEurekaMetadata() throws IOException {
    Map<String, String> metadata = metadata(Map.of());

    assertThat(metadata)
        .containsEntry("att-grpc-enabled", "true")
        .containsEntry("att-grpc-port", "9095");
  }

  @Test
  void publishesTheConfiguredGrpcEndpointAsEurekaMetadata() throws IOException {
    Map<String, String> metadata =
        metadata(Map.of("ATT_GRPC_ENABLED", "false", "ATT_GRPC_PORT", "9195"));

    assertThat(metadata)
        .containsEntry("att-grpc-enabled", "false")
        .containsEntry("att-grpc-port", "9195");
  }

  private static Map<String, String> metadata(Map<String, Object> variables) throws IOException {
    StandardEnvironment environment = new StandardEnvironment();
    environment
        .getPropertySources()
        .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
    environment.getPropertySources().addFirst(new MapPropertySource("test", variables));
    for (PropertySource<?> source :
        new YamlPropertySourceLoader()
            .load("application", new ClassPathResource("application.yml"))) {
      environment.getPropertySources().addLast(source);
    }
    return Binder.get(environment)
        .bind("eureka.instance", InstanciaEureka.class)
        .get()
        .metadataMap();
  }
}
