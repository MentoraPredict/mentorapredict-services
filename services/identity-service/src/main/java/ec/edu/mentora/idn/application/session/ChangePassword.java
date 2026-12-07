package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.account.ChangePasswordUseCase;
import ec.edu.mentora.idn.application.port.in.account.PasswordChange;
import ec.edu.mentora.idn.application.port.out.account.LocalCredentialStorePort;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/**
 * Changes the password of a local account in one transaction with the end of its other sessions.
 */
@UseCase
public final class ChangePassword implements ChangePasswordUseCase {
  private final LocalCredentialStorePort store;
  private final PasswordChangeAttempt attempt;

  public ChangePassword(LocalCredentialStorePort store, PasswordChangeAttempt attempt) {
    this.store = store;
    this.attempt = attempt;
  }

  @Override
  public Status execute(UUID institutionId, PasswordChange change) {
    try {
      return store.inTransaction(
          institutionId,
          () ->
              store
                  .findByUser(institutionId, change.userId())
                  .map(credential -> attempt.run(institutionId, credential, change))
                  .orElse(Status.REJECTED));
    } catch (IllegalStateException unavailable) {
      return Status.UNAVAILABLE;
    }
  }
}
