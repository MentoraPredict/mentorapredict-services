package ec.edu.mentora.idn.application.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.ConfirmEmergencyActivationUseCase;
import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.provider.PasswordCredentials;
import ec.edu.mentora.idn.domain.emergency.EmergencyUse;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Activates the account when password and code are right. */
@UseCase
public final class ConfirmEmergencyActivation implements ConfirmEmergencyActivationUseCase {
  private final EmergencyAccountStorePort store;
  private final EmergencyAttempts attempts;

  public ConfirmEmergencyActivation(EmergencyAccountStorePort store, EmergencyAttempts attempts) {
    this.store = store;
    this.attempts = attempts;
  }

  @Override
  public Status execute(UUID institutionId, PasswordCredentials credentials, String code) {
    try {
      return store.inTransaction(
          institutionId,
          credentials.username(),
          () ->
              attempts
                      .accept(institutionId, credentials, code, EmergencyUse.Action.ACTIVATE)
                      .isPresent()
                  ? Status.ACTIVATED
                  : Status.REJECTED);
    } catch (IllegalStateException unavailable) {
      return Status.UNAVAILABLE;
    }
  }
}
