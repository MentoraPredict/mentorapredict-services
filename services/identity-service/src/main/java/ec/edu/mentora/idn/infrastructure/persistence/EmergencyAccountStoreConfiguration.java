package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Chooses the emergency account store; without a database every operation reports it is down. */
@Configuration(proxyBeanMethods = false)
class EmergencyAccountStoreConfiguration {

  @Bean
  EmergencyAccountStorePort emergencyAccountStore(
      ObjectProvider<DataSource> dataSources,
      ObjectProvider<PlatformTransactionManager> transactionManagers) {
    DataSource dataSource = dataSources.getIfAvailable();
    PlatformTransactionManager manager = transactionManagers.getIfAvailable();
    if (dataSource == null || manager == null) {
      return new UnavailableEmergencyAccountStore();
    }
    return new JdbcEmergencyAccountStore(new InstitutionJdbc(dataSource, manager));
  }
}
