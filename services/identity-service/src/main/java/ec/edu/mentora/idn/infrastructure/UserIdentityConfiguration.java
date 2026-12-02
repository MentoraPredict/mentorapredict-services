package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.ResolveExternalIdentity;
import ec.edu.mentora.idn.application.port.in.ResolveExternalIdentityUseCase;
import ec.edu.mentora.idn.application.port.out.UserIdentityStore;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Wires the external identities; without a database every lookup reports it is down. */
@Configuration(proxyBeanMethods = false)
class UserIdentityConfiguration {

  @Bean
  UserIdentityStore userIdentityStore(
      ObjectProvider<DataSource> dataSources,
      ObjectProvider<PlatformTransactionManager> transactionManagers) {
    DataSource dataSource = dataSources.getIfAvailable();
    PlatformTransactionManager manager = transactionManagers.getIfAvailable();
    if (dataSource == null || manager == null) {
      return (institutionId, identity) -> {
        throw new IllegalStateException("Institution storage is unavailable");
      };
    }
    return new JdbcUserIdentityStore(new InstitutionJdbc(dataSource, manager));
  }

  @Bean
  ResolveExternalIdentityUseCase resolveExternalIdentityUseCase(UserIdentityStore identities) {
    return new ResolveExternalIdentity(identities);
  }
}
