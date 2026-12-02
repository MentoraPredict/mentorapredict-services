package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.port.in.account.CreateAccountResult;
import ec.edu.mentora.idn.application.port.in.account.CreateAccountUseCase;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakSettings;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountCreation;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration(proxyBeanMethods = false)
class AccountCreationConfiguration {
  private final String installationTenant;

  AccountCreationConfiguration(@Value("${mentora.events.tenant-id}") String installationTenant) {
    this.installationTenant = installationTenant;
  }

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
    CreateAccountUseCase useCase = JdbcAccountCreation.create(dataSource, manager, keycloak);
    if (installationTenant.isBlank()) {
      return useCase;
    }
    return (institutionId, personId, email) ->
        institutionId.toString().equals(installationTenant)
            ? useCase.execute(institutionId, personId, email)
            : CreateAccountResult.personNotConfirmed();
  }
}
