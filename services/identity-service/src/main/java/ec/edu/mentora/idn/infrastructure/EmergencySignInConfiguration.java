package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.ConfirmEmergencyActivation;
import ec.edu.mentora.idn.application.EmergencyAttempts;
import ec.edu.mentora.idn.application.SignInEmergencyAdministrator;
import ec.edu.mentora.idn.application.port.in.ConfirmEmergencyActivationUseCase;
import ec.edu.mentora.idn.application.port.in.SignInEmergencyAdministratorUseCase;
import ec.edu.mentora.idn.application.port.out.AccessTokenIssuerPort;
import ec.edu.mentora.idn.application.port.out.EmergencyAccountStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the use cases that check both factors. */
@Configuration(proxyBeanMethods = false)
class EmergencySignInConfiguration {

  @Bean
  ConfirmEmergencyActivationUseCase confirmEmergencyActivationUseCase(
      EmergencyAccountStore store, EmergencyAttempts attempts) {
    return new ConfirmEmergencyActivation(store, attempts);
  }

  @Bean
  SignInEmergencyAdministratorUseCase signInEmergencyAdministratorUseCase(
      EmergencyAccountStore store, EmergencyAttempts attempts, AccessTokenIssuerPort tokens) {
    return new SignInEmergencyAdministrator(store, attempts, tokens);
  }
}
