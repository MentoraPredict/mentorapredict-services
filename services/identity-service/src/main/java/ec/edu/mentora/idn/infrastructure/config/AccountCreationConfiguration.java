package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.port.in.account.CreateAccountResult;
import ec.edu.mentora.idn.application.port.in.account.CreateAccountUseCase;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakSettings;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountCreation;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration(proxyBeanMethods = false)
class AccountCreationConfiguration {
  @Bean
  CreateAccountUseCase createAccountUseCase(
      ObjectProvider<DataSource> dataSources,
      ObjectProvider<PlatformTransactionManager> transactionManagers,
      KeycloakSettings keycloak) {
    DataSource dataSource = dataSources.getIfAvailable();
    PlatformTransactionManager manager = transactionManagers.getIfAvailable();
    if (dataSource == null || manager == null) {
      return (institutionId, personId, email) -> CreateAccountResult.unavailable();
    }
    return JdbcAccountCreation.create(dataSource, manager, keycloak);
  }
}
