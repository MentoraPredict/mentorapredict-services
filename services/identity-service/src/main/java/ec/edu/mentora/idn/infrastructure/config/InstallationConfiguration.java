package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.installation.ReadInstallation;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.application.port.out.installation.InstallationStorePort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the identifier of the installation. */
@Configuration(proxyBeanMethods = false)
class InstallationConfiguration {

  @Bean
  ReadInstallationUseCase readInstallationUseCase(InstallationStorePort store) {
    return new ReadInstallation(store);
  }
}
