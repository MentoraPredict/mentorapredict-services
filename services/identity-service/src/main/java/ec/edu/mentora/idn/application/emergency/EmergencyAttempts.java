package ec.edu.mentora.idn.application.emergency;

import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorPort;
import ec.edu.mentora.idn.domain.account.LocalCredential.PasswordCredentials;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUse;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUsername;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Clock;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Checks both factors of an emergency account, counts failures, locks and records every attempt. It
 * must run inside the transaction of the username, so attempts cannot be tried in parallel.
 */
@UseCase
public final class EmergencyAttempts {
  private static final Logger LOG = LoggerFactory.getLogger(EmergencyAttempts.class);
  private final EmergencyAccountStorePort store;
  private final PasswordHashPort passwords;
  private final SecondFactorPort codes;
  private final Clock clock;

  public EmergencyAttempts(
      EmergencyAccountStorePort store,
      PasswordHashPort passwords,
      SecondFactorPort codes,
      Clock clock) {
    this.store = store;
    this.passwords = passwords;
    this.codes = codes;
    this.clock = clock;
  }

  /** The account after a successful attempt, or empty after recording why it was refused. */
  Optional<EmergencyAccount> accept(
      UUID institutionId,
      PasswordCredentials credentials,
      String code,
      EmergencyUse.Action action) {
    EmergencyAccount account = EmergencyLookup.eligible(store, institutionId, credentials, action);
    boolean locked = account != null && account.failures().lockedAt(clock.instant());
    char[] password = credentials.password();
    try {
      // The hash is computed even for a missing or locked account, to take the same time.
      boolean passwordRight =
          passwords.matches(
              password, account != null && !locked ? account.factors().passwordHash() : null);
      if (account == null || locked) {
        // Uses that are recorded are logged by the store; text that is no user name is not one.
        EmergencyLookup.unjudged(credentials, account, action)
            .ifPresentOrElse(
                use -> store.record(institutionId, use),
                () ->
                    LOG.warn(
                        "Emergency access refused: reason=NOT_A_USERNAME action={}"
                            + " institutionId={}",
                        action,
                        institutionId));
        return Optional.empty();
      }
      return judge(institutionId, account, passwordRight ? step(account, code) : 0, action);
    } finally {
      Arrays.fill(password, '\0');
    }
  }

  private long step(EmergencyAccount account, String code) {
    return codes
        .matchingStep(account.id(), account.factors().sealedSecondFactor(), code, clock.instant())
        .orElse(0);
  }

  private Optional<EmergencyAccount> judge(
      UUID institutionId, EmergencyAccount account, long step, EmergencyUse.Action action) {
    boolean right = step > account.factors().lastUsedStep();
    EmergencyAccount after = right ? account.accepted(step) : account.refused(clock.instant());
    store.save(institutionId, after);
    store.record(
        institutionId,
        new EmergencyUse(
            account.username(),
            account.id(),
            action,
            right ? EmergencyUse.Outcome.ACCEPTED : EmergencyUse.Outcome.REFUSED));
    return right ? Optional.of(after) : Optional.empty();
  }

  /** Finds the account an attempt may use and describes the attempts that cannot be judged. */
  private static final class EmergencyLookup {
    private EmergencyLookup() {}

    /**
     * Signing in needs an active account. Activating needs one that is not active, in an
     * institution where none is: the installation secret only serves to create the first one.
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
}
