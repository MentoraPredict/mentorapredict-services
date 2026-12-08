package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Chooses the user role store; without a database every operation reports it is down. */
@Configuration(proxyBeanMethods = false)
class UserRoleStoreConfiguration {

  @Bean
  UserRoleStorePort userRoleStore(
      ObjectProvider<DataSource> dataSources,
      ObjectProvider<PlatformTransactionManager> transactionManagers) {
    DataSource dataSource = dataSources.getIfAvailable();
    PlatformTransactionManager manager = transactionManagers.getIfAvailable();
    if (dataSource == null || manager == null) {
      return new UnavailableUserRoleStore();
    }
    return new JdbcUserRoleStore(new InstitutionJdbc(dataSource, manager));
  }
}
