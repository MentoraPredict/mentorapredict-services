package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.out.account.LocalCredentialStorePort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Checks the password of a local account, counting the failures that lock it. It must run inside
 * the transaction that read the credential.
 */
@UseCase
public final class PasswordCheck {
  private final LocalCredentialStorePort store;
  private final PasswordHashPort hashes;
  private final Clock clock;

  public PasswordCheck(LocalCredentialStorePort store, PasswordHashPort hashes, Clock clock) {
    this.store = store;
    this.hashes = hashes;
    this.clock = clock;
  }

  /** What the password turned out to be for that credential, if there is one. */
  public Verdict judge(UUID institutionId, @Nullable LocalCredential credential, char[] password) {
    Instant now = clock.instant();
    boolean locked = credential != null && credential.lockedAt(now);
    // The hash is computed even for a missing or locked account, to take the same time.
    boolean right =
        hashes.matches(password, credential == null || locked ? null : credential.passwordHash());
    if (locked) {
      return Verdict.LOCKED;
    }
    if (credential != null && !right) {
      store.save(institutionId, credential.refused(now));
    }
    return right ? Verdict.RIGHT : Verdict.WRONG;
  }

  /** Whether the password was right, wrong or not judged because the account is locked. */
  public enum Verdict {
    RIGHT,
    WRONG,
    LOCKED
  }
}
