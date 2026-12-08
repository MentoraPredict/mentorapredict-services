package ec.edu.mentora.idn.infrastructure.authorizer;

import ec.edu.mentora.idn.application.authorizer.PublishAuthorizerState;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcRecentRevocations;
import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;

/** Wires the publication of the authorizer state, off unless it is enabled. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.authorizer.enabled", havingValue = "true")
@EnableScheduling
// The wiring of the publication names each of its adapters.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class AuthorizerStateConfiguration {

  @Bean
  ValkeyConnection authorizerValkey(@Value("${mentora.authorizer.valkey-url}") String url) {
    return ValkeyConnection.to(url);
  }

  @Bean
  @DependsOnDatabaseInitialization
  AuthorizerStatePublisher authorizerStatePublisher(
      ValkeyConnection valkey,
      DataSource dataSource,
      PlatformTransactionManager transactions,
      ReadInstallationUseCase installation) {
    var publication =
        new PublishAuthorizerState(
            new JdbcRecentRevocations(dataSource, transactions),
            new ValkeyAuthorizerState(valkey),
            Clock.systemUTC());
    return new AuthorizerStatePublisher(publication, installation.institutionId());
  }
}
