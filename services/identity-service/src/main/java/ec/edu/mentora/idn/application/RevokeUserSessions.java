package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.in.RevokeUserSessionsResult.Status;
import ec.edu.mentora.idn.application.port.in.RevokeUserSessionsUseCase;
import ec.edu.mentora.idn.application.port.out.SessionLogoutPort;
import ec.edu.mentora.idn.application.port.out.SessionRevocationStore;
import ec.edu.mentora.idn.domain.SessionRevocation;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/**
 * Records the revocation before closing the sessions: if the identity provider fails, the tokens
 * already issued are rejected anyway and the request can be repeated.
 */
public final class RevokeUserSessions implements RevokeUserSessionsUseCase {
  private final SessionRevocationStore store;
  private final SessionLogoutPort logout;
  private final Clock clock;

  public RevokeUserSessions(SessionRevocationStore store, SessionLogoutPort logout, Clock clock) {
    this.store = store;
    this.logout = logout;
    this.clock = clock;
  }

  @Override
  public RevokeUserSessionsResult execute(UUID institutionId, UUID userId) {
    try {
      Optional<SessionRevocation> revocation = store.revoke(institutionId, userId, clock.instant());
      if (revocation.isEmpty()) {
        return RevokeUserSessionsResult.of(Status.USER_NOT_FOUND);
      }
      logout.endSessions(userId);
      return RevokeUserSessionsResult.revoked(revocation.get().revokedBefore());
    } catch (IllegalStateException unavailable) {
      return RevokeUserSessionsResult.of(Status.UNAVAILABLE);
    }
  }
}
