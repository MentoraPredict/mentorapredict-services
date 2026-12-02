package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.access.AccessProviderStorePort;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Chooses the access provider store; without a database every operation reports it is down. */
@Configuration(proxyBeanMethods = false)
class AccessProviderStoreConfiguration {

  @Bean
  AccessProviderStorePort accessProviderStore(
      ObjectProvider<DataSource> dataSources,
      ObjectProvider<PlatformTransactionManager> transactionManagers) {
    DataSource dataSource = dataSources.getIfAvailable();
    PlatformTransactionManager manager = transactionManagers.getIfAvailable();
    if (dataSource == null || manager == null) {
      return new UnavailableAccessProviderStore();
    }
    return new JdbcAccessProviderStore(new InstitutionJdbc(dataSource, manager));
  }
}
