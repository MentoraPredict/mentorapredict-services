package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.out.session.UserSessionStorePort;
import ec.edu.mentora.idn.domain.session.UserSession;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Clock;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Ends sessions, auditing the ones that end because a token was presented twice. */
@UseCase
public final class SessionEnding {
  private final UserSessionStorePort store;
  private final SignInAudit audit;
  private final Clock clock;

  public SessionEnding(UserSessionStorePort store, SignInAudit audit, Clock clock) {
    this.store = store;
    this.audit = audit;
    this.clock = clock;
  }

  void end(UUID institutionId, UserSession session) {
    store.end(institutionId, session.id(), clock.instant());
  }

  void reused(UUID institutionId, UserSession session) {
    end(institutionId, session);
    audit.reused(institutionId, session);
  }

  /** Ends every session of the user except the kept one, if any. */
  void endOthers(UUID institutionId, UUID userId, @Nullable UUID kept) {
    store.endAllOf(institutionId, userId, kept, clock.instant());
  }
}
