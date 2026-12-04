package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.events.enabled", havingValue = "true")
@EnableScheduling
class AccountEventConfiguration {
  @Bean
  @DependsOnDatabaseInitialization
  AccountOutboxRelay accountOutboxRelay(
      DataSource dataSource,
      PlatformTransactionManager transactions,
      KafkaTemplate<String, String> kafka,
      ReadInstallationUseCase installation) {
    return new AccountOutboxRelay(
        new JdbcAccountOutbox(dataSource, transactions), kafka, installation.institutionId());
  }
}
