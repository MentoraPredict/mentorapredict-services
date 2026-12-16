package ec.edu.mentora.discovery;

import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/** Settings of the Eureka client, the same for every service. Any configuration overrides them. */
public final class DiscoveryDefaults implements EnvironmentPostProcessor {

  @Override
  public void postProcessEnvironment(
      ConfigurableEnvironment environment, SpringApplication application) {
    Map<String, Object> defaults =
        Map.of(
            // On unless turned off: a service without a registry keeps working and retries.
            "spring.cloud.discovery.enabled", "${EUREKA_ENABLED:true}",
            "eureka.client.enabled", "${EUREKA_ENABLED:true}",
            "eureka.client.service-url.defaultZone", "${EUREKA_URL:http://localhost:8761/eureka/}",
            // The address, not the host name: the name of a container means nothing to the others.
            "eureka.instance.prefer-ip-address", "true",
            // Private addresses only: a Fargate task also has a link-local one (169.254) that
            // nobody else can reach.
            "spring.cloud.inetutils.preferred-networks", "10.,172.,192.168.");
    // Last: below application.yml and the environment variables.
    environment
        .getPropertySources()
        .addLast(new MapPropertySource("mentoraDiscoveryDefaults", defaults));
  }
}
