package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.CheckSessionUseCase;
import ec.edu.mentora.idn.application.port.out.session.SessionRevocationStorePort;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Compares a token with the revocation of its user and with the end of its session. */
@UseCase
public final class CheckSession implements CheckSessionUseCase {
  private final SessionRevocationStorePort store;

  public CheckSession(SessionRevocationStorePort store) {
    this.store = store;
  }

  @Override
  public boolean isRevoked(
      UUID institutionId, UUID userId, @Nullable Instant issuedAt, @Nullable UUID sessionId) {
    boolean userRevoked =
        store
            .find(institutionId, userId)
            .map(revocation -> revocation.covers(issuedAt))
            .orElse(false);
    return userRevoked || (sessionId != null && store.isSessionEnded(institutionId, sessionId));
  }
}
