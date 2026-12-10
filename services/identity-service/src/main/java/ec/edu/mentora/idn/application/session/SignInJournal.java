package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.out.account.LocalCredentialStorePort;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import ec.edu.mentora.idn.domain.account.SignInRecord.Outcome;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/**
 * Keeps what a right password changes in its account and writes down how the sign-in ended. It must
 * run inside the transaction that read the credential.
 */
@UseCase
public final class SignInJournal {
  private final LocalCredentialStorePort store;
  private final SignInAudit audit;

  public SignInJournal(LocalCredentialStorePort store, SignInAudit audit) {
    this.store = store;
    this.audit = audit;
  }

  void keep(UUID institutionId, LocalCredential credential) {
    store.save(institutionId, credential);
  }

  void record(UUID institutionId, LocalCredential credential, Outcome outcome, String address) {
    keep(institutionId, credential);
    audit.signIn(institutionId, credential, outcome, address);
  }
}
