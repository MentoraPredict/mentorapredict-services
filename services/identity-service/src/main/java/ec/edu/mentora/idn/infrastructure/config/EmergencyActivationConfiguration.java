package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.emergency.BeginEmergencyActivation;
import ec.edu.mentora.idn.application.emergency.EmergencyEnrolment;
import ec.edu.mentora.idn.application.port.in.emergency.BeginEmergencyActivationUseCase;
import ec.edu.mentora.idn.application.port.out.emergency.BootstrapSecretPort;
import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the start of an emergency account. */
@Configuration(proxyBeanMethods = false)
class EmergencyActivationConfiguration {

  @Bean
  EmergencyEnrolment emergencyEnrolment(
      EmergencyAccountStorePort store, PasswordHashPort passwords, SecondFactorPort codes) {
    return new EmergencyEnrolment(store, passwords, codes);
  }

  @Bean
  BeginEmergencyActivationUseCase beginEmergencyActivationUseCase(
      EmergencyAccountStorePort store,
      BootstrapSecretPort bootstrap,
      EmergencyEnrolment enrolment) {
    return new BeginEmergencyActivation(store, bootstrap, enrolment);
  }
}
