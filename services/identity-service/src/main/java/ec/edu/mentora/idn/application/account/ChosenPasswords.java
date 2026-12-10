package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.out.account.PasswordBlocklistPort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalPasswordPolicy;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Arrays;
import java.util.Optional;

/** Accepts or refuses the password a person chooses. */
@UseCase
public final class ChosenPasswords {
  private final PasswordHashPort hashes;
  private final PasswordBlocklistPort compromised;

  public ChosenPasswords(PasswordHashPort hashes, PasswordBlocklistPort compromised) {
    this.hashes = hashes;
    this.compromised = compromised;
  }

  /**
   * The credential with the chosen password, or empty when it does not meet the rules, is known to
   * be compromised or is the one it should replace.
   */
  public Optional<LocalCredential> choose(
      LocalCredential credential, char[] current, char[] chosen) {
    if (!LocalPasswordPolicy.acceptable(chosen, credential.account().username())
        || Arrays.equals(current, chosen)
        || compromised.contains(chosen)) {
      return Optional.empty();
    }
    return Optional.of(credential.withChosenPassword(hashes.hash(chosen)));
  }
}
