package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorPort;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires what protects the credentials of the emergency accounts. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EmergencySettings.class)
class EmergencySecretsConfiguration {

  @Bean
  PasswordHashPort passwordHash() {
    return new Argon2PasswordHash();
  }

  @Bean
  SecondFactorPort secondFactor(EmergencySettings settings) {
    return SecondFactors.of(settings);
  }
}
