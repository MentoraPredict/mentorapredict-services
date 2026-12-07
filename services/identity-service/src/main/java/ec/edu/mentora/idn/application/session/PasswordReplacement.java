package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.out.account.LocalCredentialStorePort;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import ec.edu.mentora.idn.domain.account.SignInRecord.Outcome;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** What a judged change of password leaves behind. */
@UseCase
public final class PasswordReplacement {
  private final LocalCredentialStorePort store;
  private final SessionEnding sessions;
  private final SignInAudit audit;

  public PasswordReplacement(
      LocalCredentialStorePort store, SessionEnding sessions, SignInAudit audit) {
    this.store = store;
    this.sessions = sessions;
    this.audit = audit;
  }

  void apply(UUID institutionId, LocalCredential replaced, @Nullable UUID keptSession) {
    store.save(institutionId, replaced);
    sessions.endOthers(institutionId, replaced.account().userId(), keptSession);
    audit.passwordChange(institutionId, replaced, Outcome.ACCEPTED);
  }

  /** The current password was right but the new one was refused. */
  void kept(UUID institutionId, LocalCredential credential) {
    store.save(institutionId, credential);
  }

  void refused(UUID institutionId, LocalCredential credential, Outcome outcome) {
    audit.passwordChange(institutionId, credential, outcome);
  }
}
