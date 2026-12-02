package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.account.ResolveExternalIdentity;
import ec.edu.mentora.idn.application.port.in.account.ResolveExternalIdentityUseCase;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Wires the external identities; without a database every lookup reports it is down. */
@Configuration(proxyBeanMethods = false)
class UserIdentityConfiguration {

  @Bean
  UserIdentityStorePort userIdentityStore(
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
  ResolveExternalIdentityUseCase resolveExternalIdentityUseCase(UserIdentityStorePort identities) {
    return new ResolveExternalIdentity(identities);
  }
}
