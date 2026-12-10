package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.account.ChosenPasswords;
import ec.edu.mentora.idn.application.account.PasswordCheck;
import ec.edu.mentora.idn.application.port.in.account.ChangePasswordUseCase.Status;
import ec.edu.mentora.idn.application.port.in.account.ChangePasswordUseCase.PasswordChange;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import ec.edu.mentora.idn.domain.account.SignInRecord.Outcome;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Arrays;
import java.util.UUID;

/**
 * Judges one change of password: the current one is checked as in a sign-in, so it cannot be
 * guessed from a stolen session. It must run inside the transaction that read the credential.
 */
@UseCase
public final class PasswordChangeAttempt {
  private final PasswordCheck check;
  private final ChosenPasswords passwords;
  private final PasswordReplacement replacement;

  public PasswordChangeAttempt(
      PasswordCheck check, ChosenPasswords passwords, PasswordReplacement replacement) {
    this.check = check;
    this.passwords = passwords;
    this.replacement = replacement;
  }

  Status run(UUID institutionId, LocalCredential credential, PasswordChange change) {
    char[] current = change.current();
    char[] chosen = change.chosen();
    try {
      PasswordCheck.Verdict verdict = check.judge(institutionId, credential, current);
      if (verdict != PasswordCheck.Verdict.RIGHT) {
        replacement.refused(
            institutionId,
            credential,
            verdict == PasswordCheck.Verdict.LOCKED ? Outcome.LOCKED : Outcome.REFUSED);
        return Status.REJECTED;
      }
      var replaced = passwords.choose(credential, current, chosen);
      if (replaced.isEmpty()) {
        replacement.kept(institutionId, credential.accepted());
        return Status.PASSWORD_NOT_ACCEPTABLE;
      }
      replacement.apply(institutionId, replaced.orElseThrow(), change.sessionId());
      return Status.CHANGED;
    } finally {
      Arrays.fill(current, '\0');
      Arrays.fill(chosen, '\0');
    }
  }
}
