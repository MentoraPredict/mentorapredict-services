package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.session.SessionRevocationStorePort;
import ec.edu.mentora.idn.domain.session.SessionRevocation;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Used when the service has no database. Without knowing the revocations no token can be accepted.
 */
final class UnavailableSessionRevocationStore implements SessionRevocationStorePort {
  private static final String MESSAGE = "Session revocation storage is not configured";

  @Override
  public Optional<SessionRevocation> revoke(
      UUID institutionId, UUID userId, Instant revokedBefore) {
    throw new IllegalStateException(MESSAGE);
  }

  @Override
  public Optional<SessionRevocation> find(UUID institutionId, UUID userId) {
    throw new IllegalStateException(MESSAGE);
  }

  @Override
  public boolean isSessionEnded(UUID institutionId, UUID sessionId) {
    throw new IllegalStateException(MESSAGE);
  }

  @Override
  public boolean hasProviderAccount(UUID institutionId, UUID userId) {
    throw new IllegalStateException(MESSAGE);
  }
}
