package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.infrastructure.persistence.InstitutionJdbc;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.events.enabled", havingValue = "true")
@EnableScheduling
class AccountEventConfiguration {
  @Bean
  @DependsOnDatabaseInitialization
  AccountOutboxRelay accountOutboxRelay(
      InstitutionJdbc db,
      KafkaTemplate<String, String> kafka,
      ReadInstallationUseCase installation) {
    return new AccountOutboxRelay(new JdbcAccountOutbox(db), kafka, installation.institutionId());
  }
}
