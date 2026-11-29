package ec.edu.mentora.idn.infrastructure;

import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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
  AccountOutboxRelay accountOutboxRelay(
      DataSource dataSource,
      PlatformTransactionManager transactions,
      KafkaTemplate<String, String> kafka,
      @Value("${mentora.events.tenant-id}") UUID institutionId) {
    return new AccountOutboxRelay(
        new InstitutionJdbc(dataSource, transactions), kafka, institutionId);
  }
}
