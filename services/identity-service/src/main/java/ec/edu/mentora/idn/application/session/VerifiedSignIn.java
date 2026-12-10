package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.account.ChosenPasswords;
import ec.edu.mentora.idn.application.port.in.session.SignInWithPasswordUseCase.PasswordSignInRequest;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import ec.edu.mentora.idn.domain.account.SignInRecord.Outcome;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import ec.edu.mentora.idn.application.session.SessionIssuer.SessionRoles;

/**
 * What follows a right password: the roles must allow a password alone, a temporary password must
 * be replaced and then the session opens.
 */
@UseCase
public final class VerifiedSignIn {
  private final ChosenPasswords passwords;
  private final SessionIssuer sessions;
  private final SignInJournal journal;

  public VerifiedSignIn(ChosenPasswords passwords, SessionIssuer sessions, SignInJournal journal) {
    this.passwords = passwords;
    this.sessions = sessions;
    this.journal = journal;
  }

  SessionResult complete(
      UUID institutionId, LocalCredential credential, PasswordSignInRequest request) {
    Optional<SessionRoles> roles =
        sessions.rolesFor(institutionId, credential.account().userId(), SessionSource.OWN_PASSWORD);
    if (roles.isEmpty()) {
      return stop(institutionId, credential, request, Outcome.SECOND_FACTOR_REQUIRED);
    }
    if (!credential.account().temporaryPassword()) {
      return open(institutionId, credential.accepted(), request, roles.orElseThrow());
    }
    char[] chosen = request.newPassword();
    if (chosen == null) {
      return stop(institutionId, credential, request, Outcome.CHANGE_REQUIRED);
    }
    char[] current = request.credentials().password();
    try {
      Optional<LocalCredential> replaced = passwords.choose(credential, current, chosen);
      if (replaced.isEmpty()) {
        journal.keep(institutionId, credential.accepted());
        return SessionResult.passwordNotAcceptable();
      }
      return open(institutionId, replaced.orElseThrow(), request, roles.orElseThrow());
    } finally {
      Arrays.fill(current, '\0');
      Arrays.fill(chosen, '\0');
    }
  }

  /** The password was right, but no session opens. */
  private SessionResult stop(
      UUID institutionId,
      LocalCredential credential,
      PasswordSignInRequest request,
      Outcome outcome) {
    journal.record(institutionId, credential.accepted(), outcome, request.origin().address());
    return outcome == Outcome.CHANGE_REQUIRED
        ? SessionResult.passwordChangeRequired()
        : SessionResult.rejected();
  }

  private SessionResult open(
      UUID institutionId,
      LocalCredential credential,
      PasswordSignInRequest request,
      SessionRoles roles) {
    journal.record(institutionId, credential, Outcome.ACCEPTED, request.origin().address());
    return SessionResult.opened(sessions.open(institutionId, roles, request.origin().client()));
  }
}
