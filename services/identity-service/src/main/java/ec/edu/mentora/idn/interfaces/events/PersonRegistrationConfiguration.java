package ec.edu.mentora.idn.interfaces.events;

import ec.edu.mentora.idn.application.port.in.account.ApplyPersonRegistrationUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.events.enabled", havingValue = "true")
class PersonRegistrationConfiguration {
  @Bean
  @DependsOnDatabaseInitialization
  PersonRegistrationListener personRegistrationListener(
      ApplyPersonRegistrationUseCase registrations, ReadInstallationUseCase installation) {
    return new PersonRegistrationListener(registrations, installation.institutionId());
  }
}
