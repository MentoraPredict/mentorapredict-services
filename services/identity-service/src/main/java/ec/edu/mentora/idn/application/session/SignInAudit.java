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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes down what happens to sessions and sign-ins, in the records of the institution and in the
 * log. The log only gets identifiers and outcomes: never a user name or an address.
 */
@UseCase
public final class SignInAudit {
  private static final Logger LOG = LoggerFactory.getLogger(SignInAudit.class);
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
    logSignIn(institutionId, credential.account().userId(), outcome);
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
    if (userId == null) {
      LOG.warn("Sign-in refused: method=PROVIDER institutionId={}", institutionId);
    } else {
      LOG.info(
          "Sign-in accepted: method=PROVIDER userId={} institutionId={}", userId, institutionId);
    }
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
    UUID userId = credential.account().userId();
    if (outcome == Outcome.ACCEPTED) {
      LOG.info("Password changed, other sessions ended: userId={}", userId);
    } else {
      LOG.warn("Password change refused: reason={} userId={}", outcome, userId);
    }
  }

  void reused(UUID institutionId, UserSession session) {
    records.save(
        institutionId,
        new SignInRecord(null, session.userId(), Action.RENEWAL, Outcome.REUSED),
        null);
    LOG.warn(
        "Session ended: reason=TOKEN_REUSED userId={} sessionId={}",
        session.userId(),
        session.id());
  }

  /** How the sign-in of somebody whose password was right ended. */
  private static void logSignIn(UUID institutionId, UUID userId, Outcome outcome) {
    if (outcome == Outcome.ACCEPTED) {
      LOG.info("Sign-in accepted: method=LOCAL userId={} institutionId={}", userId, institutionId);
    } else {
      LOG.warn(
          "Sign-in refused: method=LOCAL reason={} userId={} institutionId={}",
          outcome,
          userId,
          institutionId);
    }
  }
}
