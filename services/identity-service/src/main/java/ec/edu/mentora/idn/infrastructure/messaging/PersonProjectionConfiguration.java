package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.infrastructure.persistence.InstitutionJdbc;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcPersonProjection;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.events.enabled", havingValue = "true")
class PersonProjectionConfiguration {
  @Bean
  PersonProjectionConsumer personProjectionConsumer(
      DataSource dataSource,
      PlatformTransactionManager transactions,
      @Value("${mentora.events.tenant-id}") UUID institutionId) {
    InstitutionJdbc db = new InstitutionJdbc(dataSource, transactions);
    return new PersonProjectionConsumer(new JdbcPersonProjection(db), institutionId);
  }
}
