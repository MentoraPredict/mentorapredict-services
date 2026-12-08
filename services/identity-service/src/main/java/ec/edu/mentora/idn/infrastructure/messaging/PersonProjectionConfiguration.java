package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.infrastructure.persistence.InstitutionJdbc;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcPersonProjection;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.events.enabled", havingValue = "true")
class PersonProjectionConfiguration {
  @Bean
  @DependsOnDatabaseInitialization
  PersonProjectionConsumer personProjectionConsumer(
      DataSource dataSource,
      PlatformTransactionManager transactions,
      ReadInstallationUseCase installation) {
    InstitutionJdbc db = new InstitutionJdbc(dataSource, transactions);
    return new PersonProjectionConsumer(new JdbcPersonProjection(db), installation.institutionId());
  }
}
