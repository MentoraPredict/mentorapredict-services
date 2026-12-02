package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.EmergencyAttempts;
import ec.edu.mentora.idn.application.port.out.EmergencyAccountStore;
import ec.edu.mentora.idn.application.port.out.PasswordHashPort;
import ec.edu.mentora.idn.application.port.out.SecondFactorPort;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the check of both factors. */
@Configuration(proxyBeanMethods = false)
class EmergencyAttemptConfiguration {

  @Bean
  EmergencyAttempts emergencyAttempts(
      EmergencyAccountStore store, PasswordHashPort passwords, SecondFactorPort codes) {
    return new EmergencyAttempts(store, passwords, codes, Clock.systemUTC());
  }
}
