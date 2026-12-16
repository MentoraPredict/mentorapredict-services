package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase.RevokeUserSessionsResult.Status;
import ec.edu.mentora.idn.application.port.out.session.SessionRevocationStorePort;
import ec.edu.mentora.idn.domain.session.UserSession.SessionRevocation;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Records the revocation before closing the sessions: if the identity provider fails, the tokens
 * already issued are rejected anyway and the request can be repeated. A user without an account in
 * the provider has nothing to close there.
 */
@UseCase
public final class ManageSessionRevocation implements SessionRevocationUseCase {
  private static final Logger LOG = LoggerFactory.getLogger(ManageSessionRevocation.class);
  private final SessionRevocationStorePort store;
  private final ProviderSessions providers;
  private final Clock clock;

  public ManageSessionRevocation(
      SessionRevocationStorePort store, ProviderSessions providers, Clock clock) {
    this.store = store;
    this.providers = providers;
    this.clock = clock;
  }

  @Override
  public RevokeUserSessionsResult revoke(UUID institutionId, UUID userId) {
    Optional<SessionRevocation> revocation = store.revoke(institutionId, userId, clock.instant());
    if (revocation.isEmpty()) {
      return RevokeUserSessionsResult.of(Status.USER_NOT_FOUND);
    }
    LOG.info("Sessions revoked: userId={} institutionId={}", userId, institutionId);
    providers.endAll(institutionId, userId);
    return RevokeUserSessionsResult.revoked(revocation.get().revokedBefore());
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
