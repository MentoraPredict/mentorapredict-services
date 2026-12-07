package ec.edu.mentora.idn.application.emergency;

import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorPort;
import ec.edu.mentora.idn.application.port.out.provider.PasswordCredentials;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyUse;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Clock;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

/**
 * Checks both factors of an emergency account, counts failures, locks and records every attempt. It
 * must run inside the transaction of the username, so attempts cannot be tried in parallel.
 */
@UseCase
public final class EmergencyAttempts {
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
        EmergencyLookup.unjudged(credentials, account, action)
            .ifPresent(use -> store.record(institutionId, use));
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
}
