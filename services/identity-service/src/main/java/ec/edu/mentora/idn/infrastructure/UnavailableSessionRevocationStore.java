package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.port.out.SessionRevocationStore;
import ec.edu.mentora.idn.domain.SessionRevocation;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Used when the service has no database. Without knowing the revocations no token can be accepted.
 */
final class UnavailableSessionRevocationStore implements SessionRevocationStore {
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
}
