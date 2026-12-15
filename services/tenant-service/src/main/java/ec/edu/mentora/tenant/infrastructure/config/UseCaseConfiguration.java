package ec.edu.mentora.tenant.infrastructure.config;

import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.tenant.application.institution.SyncInstitution.InitialName;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;

/** Assembles every class of the application layer marked with {@link UseCase}. */
@Configuration(proxyBeanMethods = false)
@ComponentScan(
    basePackages = "ec.edu.mentora.tenant.application",
    useDefaultFilters = false,
    includeFilters = @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = UseCase.class))
class UseCaseConfiguration {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  InitialName initialInstitutionName(
      @Value("${mentora.tenant.initial-name:Institución sin nombre}") String name) {
    return new InitialName(name);
  }
}
