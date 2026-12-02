package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.ConfirmEmergencyActivationUseCase;
import ec.edu.mentora.idn.application.port.out.EmergencyAccountStore;
import ec.edu.mentora.idn.application.port.out.PasswordCredentials;
import ec.edu.mentora.idn.domain.EmergencyUse;
import java.util.UUID;

/** Activates the account when password and code are right. */
public final class ConfirmEmergencyActivation implements ConfirmEmergencyActivationUseCase {
  private final EmergencyAccountStore store;
  private final EmergencyAttempts attempts;

  public ConfirmEmergencyActivation(EmergencyAccountStore store, EmergencyAttempts attempts) {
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
