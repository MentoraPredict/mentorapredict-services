package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.emergency.ConfirmEmergencyActivation;
import ec.edu.mentora.idn.application.emergency.EmergencyAttempts;
import ec.edu.mentora.idn.application.emergency.SignInEmergencyAdministrator;
import ec.edu.mentora.idn.application.port.in.emergency.ConfirmEmergencyActivationUseCase;
import ec.edu.mentora.idn.application.port.in.emergency.SignInEmergencyAdministratorUseCase;
import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.token.AccessTokenIssuerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the use cases that check both factors. */
@Configuration(proxyBeanMethods = false)
class EmergencySignInConfiguration {

  @Bean
  ConfirmEmergencyActivationUseCase confirmEmergencyActivationUseCase(
      EmergencyAccountStorePort store, EmergencyAttempts attempts) {
    return new ConfirmEmergencyActivation(store, attempts);
  }

  @Bean
  SignInEmergencyAdministratorUseCase signInEmergencyAdministratorUseCase(
      EmergencyAccountStorePort store, EmergencyAttempts attempts, AccessTokenIssuerPort tokens) {
    return new SignInEmergencyAdministrator(store, attempts, tokens);
  }
}
