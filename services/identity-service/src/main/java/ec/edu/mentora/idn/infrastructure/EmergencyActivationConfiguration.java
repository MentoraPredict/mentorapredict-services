package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.BeginEmergencyActivation;
import ec.edu.mentora.idn.application.EmergencyEnrolment;
import ec.edu.mentora.idn.application.port.in.BeginEmergencyActivationUseCase;
import ec.edu.mentora.idn.application.port.out.BootstrapSecretPort;
import ec.edu.mentora.idn.application.port.out.EmergencyAccountStore;
import ec.edu.mentora.idn.application.port.out.PasswordHashPort;
import ec.edu.mentora.idn.application.port.out.SecondFactorPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the start of an emergency account. */
@Configuration(proxyBeanMethods = false)
class EmergencyActivationConfiguration {

  @Bean
  EmergencyEnrolment emergencyEnrolment(
      EmergencyAccountStore store, PasswordHashPort passwords, SecondFactorPort codes) {
    return new EmergencyEnrolment(store, passwords, codes);
  }

  @Bean
  BeginEmergencyActivationUseCase beginEmergencyActivationUseCase(
      EmergencyAccountStore store, BootstrapSecretPort bootstrap, EmergencyEnrolment enrolment) {
    return new BeginEmergencyActivation(store, bootstrap, enrolment);
  }
}
