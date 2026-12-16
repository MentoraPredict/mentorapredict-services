package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult.Status;
import ec.edu.mentora.idn.application.session.SessionIssuer.SessionRoles;
import ec.edu.mentora.idn.domain.session.UserSession;
import ec.edu.mentora.idn.domain.session.UserSession.PresentedToken;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decides what a presented token gets. A session ends when its token had been used, when the
 * institution stopped offering the method that opened it or when the roles of the user now ask for
 * more than that method gives. It must run inside the transaction of the session.
 */
@UseCase
public final class SessionRenewal {
  private static final Logger LOG = LoggerFactory.getLogger(SessionRenewal.class);
  private final SessionMethods methods;
  private final SessionIssuer sessions;
  private final SessionEnding ending;
  private final Clock clock;

  public SessionRenewal(
      SessionMethods methods, SessionIssuer sessions, SessionEnding ending, Clock clock) {
    this.methods = methods;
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
        methods.offered(institutionId, session.source())
            ? sessions.rolesFor(institutionId, session.userId(), session.source())
            : Optional.empty();
    if (roles.isEmpty()) {
      ending.end(institutionId, session);
      LOG.info(
          "Session ended: reason=NO_LONGER_ADMITTED userId={} sessionId={}",
          session.userId(),
          session.id());
      return SessionResult.of(Status.REJECTED);
    }
    return SessionResult.opened(sessions.renew(institutionId, session, hash, roles.orElseThrow()));
  }
}
