package ec.edu.mentora.idn.application.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.BeginEmergencyActivationUseCase;
import ec.edu.mentora.idn.application.port.in.emergency.EmergencyActivationResult;
import ec.edu.mentora.idn.application.port.out.emergency.BootstrapSecretPort;
import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.provider.PasswordCredentials;
import ec.edu.mentora.idn.domain.emergency.EmergencyUsername;
import ec.edu.mentora.idn.domain.emergency.PasswordPolicy;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Arrays;
import java.util.UUID;

/** Starts the first emergency account of the institution with the installation secret. */
@UseCase
public final class BeginEmergencyActivation implements BeginEmergencyActivationUseCase {
  private final EmergencyAccountStorePort store;
  private final BootstrapSecretPort bootstrap;
  private final EmergencyEnrolment enrolment;

  public BeginEmergencyActivation(
      EmergencyAccountStorePort store,
      BootstrapSecretPort bootstrap,
      EmergencyEnrolment enrolment) {
    this.store = store;
    this.bootstrap = bootstrap;
    this.enrolment = enrolment;
  }

  @Override
  public EmergencyActivationResult execute(
      UUID institutionId, PasswordCredentials credentials, String activationSecret) {
    EmergencyUsername username = EmergencyUsername.read(credentials.username()).orElse(null);
    char[] password = credentials.password();
    try {
      if (username == null || !PasswordPolicy.acceptable(password)) {
        return EmergencyActivationResult.of(EmergencyActivationResult.Status.INVALID);
      }
      return store.inTransaction(
          institutionId,
          username.value(),
          () -> {
            if (!store.hasActive(institutionId) && bootstrap.matches(activationSecret)) {
              return EmergencyActivationResult.enrolled(
                  enrolment.enrol(institutionId, username, password));
            }
            enrolment.refuse(institutionId, username);
            return EmergencyActivationResult.of(EmergencyActivationResult.Status.REJECTED);
          });
    } catch (IllegalStateException unavailable) {
      return EmergencyActivationResult.of(EmergencyActivationResult.Status.UNAVAILABLE);
    } finally {
      Arrays.fill(password, '\0');
    }
  }
}
