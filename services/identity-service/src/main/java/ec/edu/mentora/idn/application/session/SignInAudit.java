package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.out.account.SignInRecordPort;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import ec.edu.mentora.idn.domain.account.SignInRecord;
import ec.edu.mentora.idn.domain.account.SignInRecord.Action;
import ec.edu.mentora.idn.domain.account.SignInRecord.Outcome;
import ec.edu.mentora.idn.domain.session.UserSession;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Writes down what happens to sessions and sign-ins. */
@UseCase
public final class SignInAudit {
  private final SignInRecordPort records;

  public SignInAudit(SignInRecordPort records) {
    this.records = records;
  }

  void signIn(UUID institutionId, LocalCredential credential, Outcome outcome, String address) {
    records.save(
        institutionId,
        new SignInRecord(
            credential.account().username(),
            credential.account().userId(),
            Action.SIGN_IN,
            outcome),
        address);
  }

  void signInRefused(
      UUID institutionId, @Nullable String username, boolean locked, String address) {
    Outcome outcome = locked ? Outcome.LOCKED : Outcome.REFUSED;
    records.save(institutionId, new SignInRecord(username, null, Action.SIGN_IN, outcome), address);
  }

  /** A sign-in a provider answered for: with the user it admitted, or refused. */
  void providerSignIn(UUID institutionId, @Nullable UUID userId, String address) {
    Outcome outcome = userId == null ? Outcome.REFUSED : Outcome.ACCEPTED;
    records.save(institutionId, new SignInRecord(null, userId, Action.SIGN_IN, outcome), address);
  }

  /** A change of password comes from a signed-in user, so no address is kept. */
  void passwordChange(UUID institutionId, LocalCredential credential, Outcome outcome) {
    records.save(
        institutionId,
        new SignInRecord(
            credential.account().username(),
            credential.account().userId(),
            Action.PASSWORD_CHANGE,
            outcome),
        null);
  }

  void reused(UUID institutionId, UserSession session) {
    records.save(
        institutionId,
        new SignInRecord(null, session.userId(), Action.RENEWAL, Outcome.REUSED),
        null);
  }
}
