package ec.edu.mentora.platform.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class CorrelationAutoConfigurationTest {

  private static final String ENABLED = "mentora.logging.correlation.enabled=true";

  private final WebApplicationContextRunner service =
      new WebApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(CorrelationAutoConfiguration.class));

  @Test
  void createsNothingUnlessTheServiceTurnsItOn() {
    service.run(context -> assertThat(context).doesNotHaveBean("correlationFilter"));
  }

  @Test
  void registersBothFiltersInAResourceServer() {
    service
        .withPropertyValues(ENABLED)
        .run(
            context -> {
              assertThat(context).hasBean("correlationFilter");
              assertThat(context).hasBean("correlationCallerFilter");
            });
  }

  @Test
  void readsNoTokenInAServiceThatIsNotAResourceServer() {
    service
        .withPropertyValues(ENABLED)
        .withClassLoader(new FilteredClassLoader(JwtAuthenticationToken.class))
        .run(
            context -> {
              assertThat(context).hasBean("correlationFilter");
              assertThat(context).doesNotHaveBean("correlationCallerFilter");
            });
  }
}
