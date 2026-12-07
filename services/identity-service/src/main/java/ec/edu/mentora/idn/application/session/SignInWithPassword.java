package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.PasswordSignInRequest;
import ec.edu.mentora.idn.application.port.in.session.SessionResult;
import ec.edu.mentora.idn.application.port.in.session.SessionResult.Status;
import ec.edu.mentora.idn.application.port.in.session.SignInWithPasswordUseCase;
import ec.edu.mentora.idn.application.port.out.account.LocalCredentialStorePort;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/**
 * Signs in with a local account. The account is read, judged and updated in one transaction; when
 * no token can be signed, nothing of the sign-in is kept.
 */
@UseCase
public final class SignInWithPassword implements SignInWithPasswordUseCase {
  private final LocalCredentialStorePort store;
  private final SignInGate gate;
  private final PasswordSignInAttempt attempt;

  public SignInWithPassword(
      LocalCredentialStorePort store, SignInGate gate, PasswordSignInAttempt attempt) {
    this.store = store;
    this.gate = gate;
    this.attempt = attempt;
  }

  @Override
  public SessionResult execute(UUID institutionId, PasswordSignInRequest request) {
    try {
      if (gate.closedTo(institutionId, request.origin().address())) {
        return SessionResult.of(Status.TOO_MANY_ATTEMPTS);
      }
      boolean offered = gate.offers(institutionId, request.methodId());
      return store.inTransaction(institutionId, () -> attempt.run(institutionId, request, offered));
    } catch (IllegalStateException unavailable) {
      return SessionResult.of(Status.UNAVAILABLE);
    }
  }
}
