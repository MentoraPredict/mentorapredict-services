package ec.edu.mentora.tenant.infrastructure.persistence;

import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Gives every store its access to the database; without one, each operation reports it is down. */
@Configuration(proxyBeanMethods = false)
class PersistenceConfiguration {

  @Bean
  InstitutionJdbc institutionJdbc(
      ObjectProvider<DataSource> dataSources,
      ObjectProvider<PlatformTransactionManager> transactionManagers) {
    DataSource dataSource = dataSources.getIfAvailable();
    PlatformTransactionManager manager = transactionManagers.getIfAvailable();
    if (dataSource == null || manager == null) {
      return InstitutionJdbc.withoutDatabase();
    }
    return new InstitutionJdbc(dataSource, manager);
  }

  @Bean
  JdbcInstitutionStore institutionStore(InstitutionJdbc db) {
    return new JdbcInstitutionStore(db);
  }

  @Bean
  JdbcHistoryStore historyStore(InstitutionJdbc db) {
    return new JdbcHistoryStore(db);
  }

  @Bean
  JdbcParameterStore parameterStore(InstitutionJdbc db) {
    return new JdbcParameterStore(db);
  }

  @Bean
  JdbcEventOutbox eventOutbox(InstitutionJdbc db) {
    return new JdbcEventOutbox(db);
  }
}
