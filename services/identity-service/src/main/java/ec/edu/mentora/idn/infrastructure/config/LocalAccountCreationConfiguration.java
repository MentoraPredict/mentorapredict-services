package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.account.TemporaryCredentials;
import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult;
import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountUseCase;
import ec.edu.mentora.idn.application.port.out.account.TemporaryPasswordPort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcLocalAccountCreation;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Wires the creation of local accounts; without a database it reports it is down. */
@Configuration(proxyBeanMethods = false)
// The wiring names the use case and each of its ports.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class LocalAccountCreationConfiguration {

  @Bean
  TemporaryCredentials temporaryCredentials(
      TemporaryPasswordPort passwords, PasswordHashPort hashes) {
    return new TemporaryCredentials(passwords, hashes);
  }

  @Bean
  CreateLocalAccountUseCase createLocalAccountUseCase(
      ObjectProvider<DataSource> dataSources,
      ObjectProvider<PlatformTransactionManager> transactionManagers,
      TemporaryCredentials temporary) {
    DataSource dataSource = dataSources.getIfAvailable();
    PlatformTransactionManager manager = transactionManagers.getIfAvailable();
    if (dataSource == null || manager == null) {
      return (institutionId, personId, name) ->
          CreateLocalAccountResult.of(CreateLocalAccountResult.Status.UNAVAILABLE);
    }
    return JdbcLocalAccountCreation.create(dataSource, manager, temporary);
  }
}
