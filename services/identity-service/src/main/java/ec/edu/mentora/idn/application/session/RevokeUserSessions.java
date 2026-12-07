package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsResult.Status;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsUseCase;
import ec.edu.mentora.idn.application.port.out.session.SessionLogoutPort;
import ec.edu.mentora.idn.application.port.out.session.SessionRevocationStorePort;
import ec.edu.mentora.idn.domain.session.SessionRevocation;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/**
 * Records the revocation before closing the sessions: if the identity provider fails, the tokens
 * already issued are rejected anyway and the request can be repeated. A user without an account in
 * the provider has nothing to close there.
 */
@UseCase
public final class RevokeUserSessions implements RevokeUserSessionsUseCase {
  private final SessionRevocationStorePort store;
  private final SessionLogoutPort logout;
  private final Clock clock;

  public RevokeUserSessions(
      SessionRevocationStorePort store, SessionLogoutPort logout, Clock clock) {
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
      if (store.hasProviderAccount(institutionId, userId)) {
        logout.endSessions(userId);
      }
      return RevokeUserSessionsResult.revoked(revocation.get().revokedBefore());
    } catch (IllegalStateException unavailable) {
      return RevokeUserSessionsResult.of(Status.UNAVAILABLE);
    }
  }
}
