package ec.edu.mentora.idn.application.port.out.session;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.idn.domain.session.PendingSignIn.SignInGrant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Keeps the sign-ins waiting at a provider and the one-time codes given after them, by the hash of
 * their random value. Taking one removes it, so each works once. Every method may fail with {@link
 * ServiceUnavailableException} when the storage cannot answer.
 */
public interface RedirectSignInStorePort {
  <T> T inTransaction(UUID institutionId, Supplier<T> operation);

  /** Also forgets the ones that already expired. */
  void keepPending(UUID institutionId, String stateHash, PendingSignIn pending);

  Optional<PendingSignIn> takePending(UUID institutionId, String stateHash);

  void keepGrant(UUID institutionId, String codeHash, SignInGrant grant);

  Optional<SignInGrant> takeGrant(UUID institutionId, String codeHash);
}
