package ec.edu.mentora.idn.infrastructure.persistence;

import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Wires the stores of the sign-in with a password. */
@Configuration(proxyBeanMethods = false)
class SignInStoreConfiguration {

  @Bean
  SignInStores signInStores(
      ObjectProvider<DataSource> dataSources,
      ObjectProvider<PlatformTransactionManager> transactionManagers) {
    return SignInStores.of(dataSources.getIfAvailable(), transactionManagers.getIfAvailable());
  }
}
