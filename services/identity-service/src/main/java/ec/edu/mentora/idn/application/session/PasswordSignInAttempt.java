package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.account.PasswordCheck;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.application.port.in.session.SignInWithPasswordUseCase.PasswordSignInRequest;
import ec.edu.mentora.idn.application.port.out.account.LocalCredentialStorePort;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalUsername;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Judges the credentials of one sign-in. It must run inside the transaction of the store. */
@UseCase
public final class PasswordSignInAttempt {
  private static final Logger LOG = LoggerFactory.getLogger(PasswordSignInAttempt.class);
  private final LocalCredentialStorePort store;
  private final PasswordCheck check;
  private final VerifiedSignIn verified;
  private final SignInAudit audit;

  public PasswordSignInAttempt(
      LocalCredentialStorePort store,
      PasswordCheck check,
      VerifiedSignIn verified,
      SignInAudit audit) {
    this.store = store;
    this.check = check;
    this.verified = verified;
    this.audit = audit;
  }

  SessionResult run(UUID institutionId, PasswordSignInRequest request, boolean offered) {
    Optional<String> username = LocalUsername.read(request.credentials().username());
    // Without the method no account is read, so every account answers as a missing one.
    LocalCredential credential =
        offered
            ? username.flatMap(name -> store.findByUsername(institutionId, name)).orElse(null)
            : null;
    char[] password = request.credentials().password();
    try {
      var verdict = check.judge(institutionId, credential, password);
      if (credential != null && verdict == PasswordCheck.Verdict.RIGHT) {
        return verified.complete(institutionId, credential, request);
      }
      return refuse(institutionId, request, credential, verdict == PasswordCheck.Verdict.LOCKED);
    } finally {
      Arrays.fill(password, '\0');
    }
  }

  private SessionResult refuse(
      UUID institutionId,
      PasswordSignInRequest request,
      @Nullable LocalCredential credential,
      boolean locked) {
    String username = LocalUsername.read(request.credentials().username()).orElse(null);
    audit.signInRefused(institutionId, username, locked, request.origin().address());
    // The user name stays out of the log: the identifier is enough to find the account.
    LOG.warn(
        "Sign-in refused: method=LOCAL reason={} userId={} institutionId={}",
        locked ? "LOCKED" : "BAD_CREDENTIALS",
        credential == null ? "unknown" : credential.account().userId(),
        institutionId);
    return SessionResult.rejected();
  }
}
