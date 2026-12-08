package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.installation.InstallationStorePort;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Chooses the installation store; without a database the identifier cannot be read. */
@Configuration(proxyBeanMethods = false)
class InstallationStoreConfiguration {

  @Bean
  InstallationStorePort installationStore(ObjectProvider<DataSource> dataSources) {
    DataSource dataSource = dataSources.getIfAvailable();
    if (dataSource == null) {
      return () -> {
        throw new IllegalStateException("Institution storage is unavailable");
      };
    }
    return new JdbcInstallationStore(dataSource);
  }
}
