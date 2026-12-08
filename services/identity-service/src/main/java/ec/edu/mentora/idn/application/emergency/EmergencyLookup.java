package ec.edu.mentora.idn.application.emergency;

import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.provider.PasswordCredentials;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyUse;
import ec.edu.mentora.idn.domain.emergency.EmergencyUsername;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Finds the account an attempt may use and describes the attempts that cannot be judged. */
final class EmergencyLookup {
  private EmergencyLookup() {}

  /**
   * Signing in needs an active account. Activating needs one that is not active, in an institution
   * where none is: the installation secret only serves to create the first one.
   */
  static @Nullable EmergencyAccount eligible(
      EmergencyAccountStorePort store,
      UUID institutionId,
      PasswordCredentials credentials,
      EmergencyUse.Action action) {
    boolean signingIn = action == EmergencyUse.Action.SIGN_IN;
    if (!signingIn && store.hasActive(institutionId)) {
      return null;
    }
    return EmergencyUsername.read(credentials.username())
        .flatMap(username -> store.find(institutionId, username))
        .filter(account -> account.active() == signingIn)
        .orElse(null);
  }

  /** What to record of a missing or locked account. Text that is no username is not kept. */
  static Optional<EmergencyUse> unjudged(
      PasswordCredentials credentials,
      @Nullable EmergencyAccount locked,
      EmergencyUse.Action action) {
    return EmergencyUsername.read(credentials.username())
        .map(
            username ->
                new EmergencyUse(
                    username,
                    locked == null ? null : locked.id(),
                    action,
                    locked == null ? EmergencyUse.Outcome.REFUSED : EmergencyUse.Outcome.LOCKED));
  }
}
