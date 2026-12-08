package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.CheckSessionUseCase;
import ec.edu.mentora.idn.application.port.out.session.SessionRevocationStorePort;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Compares the moment a token was issued with the revocation of its user. */
public final class CheckSession implements CheckSessionUseCase {
  private final SessionRevocationStorePort store;

  public CheckSession(SessionRevocationStorePort store) {
    this.store = store;
  }

  @Override
  public boolean isRevoked(UUID institutionId, UUID userId, @Nullable Instant issuedAt) {
    return store
        .find(institutionId, userId)
        .map(revocation -> revocation.covers(issuedAt))
        .orElse(false);
  }
}
