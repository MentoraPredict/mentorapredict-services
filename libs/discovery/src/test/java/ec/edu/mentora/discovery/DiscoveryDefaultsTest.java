package ec.edu.mentora.discovery;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class DiscoveryDefaultsTest {

  private final StandardEnvironment environment = new StandardEnvironment();

  private void apply(Map<String, Object> variables) {
    // Without the variables of the machine that runs the test.
    environment.getPropertySources().remove("systemEnvironment");
    environment.getPropertySources().addFirst(new MapPropertySource("test", variables));
    new DiscoveryDefaults().postProcessEnvironment(environment, new SpringApplication());
  }

  @Test
  void aServiceRegistersUnlessTurnedOff() {
    apply(Map.of());

    assertThat(environment.getProperty("eureka.client.enabled")).isEqualTo("true");
    assertThat(environment.getProperty("spring.cloud.discovery.enabled")).isEqualTo("true");
  }

  @Test
  void theTwoVariablesTurnRegistrationOffAndNameTheRegistry() {
    apply(Map.of("EUREKA_ENABLED", "false", "EUREKA_URL", "http://registry:8761/eureka/"));

    assertThat(environment.getProperty("eureka.client.enabled")).isEqualTo("false");
    assertThat(environment.getProperty("eureka.client.service-url.defaultZone"))
        .isEqualTo("http://registry:8761/eureka/");
    assertThat(environment.getProperty("eureka.instance.prefer-ip-address")).isEqualTo("true");
  }

  @Test
  void theConfigurationOfAServiceWins() {
    apply(Map.of("eureka.instance.prefer-ip-address", "false"));

    assertThat(environment.getProperty("eureka.instance.prefer-ip-address")).isEqualTo("false");
  }
}
