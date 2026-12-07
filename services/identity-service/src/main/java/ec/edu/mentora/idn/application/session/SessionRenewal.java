package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.access.LocalSignInMethod;
import ec.edu.mentora.idn.application.port.in.session.SessionResult;
import ec.edu.mentora.idn.application.port.in.session.SessionResult.Status;
import ec.edu.mentora.idn.domain.session.PresentedToken;
import ec.edu.mentora.idn.domain.session.UserSession;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/**
 * Decides what a presented token gets. A session ends when its token had been used, when the
 * institution stopped offering the local accounts or when the roles of the user now ask for more
 * than a password. It must run inside the transaction of the session.
 */
@UseCase
public final class SessionRenewal {
  private final LocalSignInMethod method;
  private final SessionIssuer sessions;
  private final SessionEnding ending;
  private final Clock clock;

  public SessionRenewal(
      LocalSignInMethod method, SessionIssuer sessions, SessionEnding ending, Clock clock) {
    this.method = method;
    this.sessions = sessions;
    this.ending = ending;
    this.clock = clock;
  }

  SessionResult of(UUID institutionId, PresentedToken presented, String hash) {
    UserSession session = presented.session();
    if (presented.used()) {
      ending.reused(institutionId, session);
      return SessionResult.of(Status.REJECTED);
    }
    if (!session.renewableAt(clock.instant())) {
      return SessionResult.of(Status.REJECTED);
    }
    Optional<SessionRoles> roles =
        method.offered(institutionId)
            ? sessions.rolesFor(institutionId, session.userId())
            : Optional.empty();
    if (roles.isEmpty()) {
      ending.end(institutionId, session);
      return SessionResult.of(Status.REJECTED);
    }
    return SessionResult.opened(sessions.renew(institutionId, session, hash, roles.orElseThrow()));
  }
}
