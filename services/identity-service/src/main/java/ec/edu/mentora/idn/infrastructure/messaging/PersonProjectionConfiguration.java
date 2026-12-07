package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcPersonProjection;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.events.enabled", havingValue = "true")
class PersonProjectionConfiguration {
  @Bean
  @DependsOnDatabaseInitialization
  PersonProjectionConsumer personProjectionConsumer(
      JdbcPersonProjection people, ReadInstallationUseCase installation) {
    return new PersonProjectionConsumer(people, installation.institutionId());
  }
}
