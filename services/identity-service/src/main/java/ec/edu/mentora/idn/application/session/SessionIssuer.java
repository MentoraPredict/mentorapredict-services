package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.IssuedSession;
import ec.edu.mentora.idn.application.port.out.authorizationstate.InstitutionStatePort;
import ec.edu.mentora.idn.domain.session.UserSession;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Opens and renews sessions with the roles the user has at that moment. It must run inside a
 * transaction, so a session is only kept when its access token could be signed.
 */
@UseCase
public final class SessionIssuer {
  private final AdmittedRoles admitted;
  private final SessionTokens tokens;
  private final Clock clock;
  private final InstitutionStatePort institutions;

  public SessionIssuer(
      AdmittedRoles admitted,
      SessionTokens tokens,
      Clock clock,
      InstitutionStatePort institutions) {
    this.admitted = admitted;
    this.tokens = tokens;
    this.clock = clock;
    this.institutions = institutions;
  }

  /**
   * Empty when the institution is suspended, or when the roles of the user ask for more than that
   * way of signing in gives. Every session is opened and renewed through here.
   */
  Optional<SessionRoles> rolesFor(UUID institutionId, UUID userId, SessionSource source) {
    return institutions.suspended(institutionId)
        ? Optional.empty()
        : admitted.of(institutionId, userId, source);
  }

  IssuedSession open(UUID institutionId, SessionRoles user, SessionClient client) {
    UserSession session =
        UserSession.open(UUID.randomUUID(), user.userId(), client, clock.instant())
            .openedWith(user.source());
    return tokens.first(institutionId, session, user.roles());
  }

  IssuedSession renew(UUID institutionId, UserSession session, String usedHash, SessionRoles user) {
    return tokens.next(institutionId, session.renewedAt(clock.instant()), usedHash, user.roles());
  }

  /** A user who may hold a session opened that way, and their roles. */
  record SessionRoles(UUID userId, Set<String> roles, SessionSource source) {
    SessionRoles {
      roles = Set.copyOf(roles);
    }
  }
}
