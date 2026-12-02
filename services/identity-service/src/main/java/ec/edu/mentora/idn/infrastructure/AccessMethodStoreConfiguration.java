package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.port.out.AccessMethodStore;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Chooses the access method store; without a database every operation reports it is down. */
@Configuration(proxyBeanMethods = false)
class AccessMethodStoreConfiguration {

  @Bean
  AccessMethodStore accessMethodStore(
      ObjectProvider<DataSource> dataSources,
      ObjectProvider<PlatformTransactionManager> transactionManagers) {
    DataSource dataSource = dataSources.getIfAvailable();
    PlatformTransactionManager manager = transactionManagers.getIfAvailable();
    if (dataSource == null || manager == null) {
      return new UnavailableAccessMethodStore();
    }
    return new JdbcAccessMethodStore(new InstitutionJdbc(dataSource, manager));
  }
}
