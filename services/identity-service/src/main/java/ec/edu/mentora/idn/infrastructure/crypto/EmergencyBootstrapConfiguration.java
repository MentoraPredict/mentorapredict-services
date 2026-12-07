package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.port.out.emergency.BootstrapSecretPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the secret that creates the first emergency administrator. */
@Configuration(proxyBeanMethods = false)
class EmergencyBootstrapConfiguration {

  @Bean
  BootstrapSecretPort bootstrapSecret(EmergencySettings settings) {
    return new InstallationBootstrapSecret(settings);
  }
}
