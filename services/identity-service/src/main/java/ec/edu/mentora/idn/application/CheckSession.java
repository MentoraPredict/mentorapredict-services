package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.CheckSessionUseCase;
import ec.edu.mentora.idn.application.port.out.SessionRevocationStore;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Compares the moment a token was issued with the revocation of its user. */
public final class CheckSession implements CheckSessionUseCase {
  private final SessionRevocationStore store;

  public CheckSession(SessionRevocationStore store) {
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
