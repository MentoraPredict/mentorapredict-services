package ec.edu.mentora.idn.application.port.out.session;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.session.UserSession;
import ec.edu.mentora.idn.domain.session.UserSession.PresentedToken;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the sessions identity-service opens and the hashes of the tokens that renew them. Every
 * method may fail with {@link ServiceUnavailableException} when the storage cannot answer.
 */
public interface UserSessionStorePort {
  <T> T inTransaction(UUID institutionId, Supplier<T> operation);

  void open(UUID institutionId, UserSession session, String tokenHash);

  /**
   * The session of the token with that hash. The session stays locked until the transaction ends,
   * so a token cannot be used twice at once.
   */
  Optional<PresentedToken> present(UUID institutionId, String tokenHash);

  /** Marks the used token and records the next one with the new idle limit of the session. */
  void rotate(UUID institutionId, UserSession renewed, String usedHash, String nextHash);

  /** Ends the session; ending an ended one changes nothing. */
  void end(UUID institutionId, UUID sessionId, Instant moment);

  /** Ends every session of the user except the kept one, if any. */
  void endAllOf(UUID institutionId, UUID userId, @Nullable UUID kept, Instant moment);
}
