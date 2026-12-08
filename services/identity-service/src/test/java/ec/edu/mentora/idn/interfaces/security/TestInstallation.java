package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.application.port.out.installation.InstallationStorePort;
import java.util.UUID;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Test support: the API tests run without a database, where the identifier of the installation
 * cannot be read. Here it is a fixed one.
 */
@TestConfiguration(proxyBeanMethods = false)
class TestInstallation {
  static final UUID INSTITUTION = UUID.fromString("0f9b6c1e-2a4d-4f7b-9c3e-5d8a1b2c3d4e");

  @Bean
  @Primary
  InstallationStorePort fixedInstallationStore() {
    return () -> INSTITUTION;
  }
}
