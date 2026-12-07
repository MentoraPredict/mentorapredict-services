package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.emergency.EmergencyAttempts;
import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorPort;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the check of both factors. */
@Configuration(proxyBeanMethods = false)
class EmergencyAttemptConfiguration {

  @Bean
  EmergencyAttempts emergencyAttempts(
      EmergencyAccountStorePort store, PasswordHashPort passwords, SecondFactorPort codes) {
    return new EmergencyAttempts(store, passwords, codes, Clock.systemUTC());
  }
}
