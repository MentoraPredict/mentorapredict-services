package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.IssuedSession;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.domain.session.SessionClient;
import ec.edu.mentora.idn.domain.session.SessionSource;
import ec.edu.mentora.idn.domain.session.UserSession;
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
  private final UserRoleStorePort roles;
  private final SessionTokens tokens;
  private final Clock clock;
  private final SignInPolicy policy;

  public SessionIssuer(
      UserRoleStorePort roles, SessionTokens tokens, Clock clock, SignInPolicy policy) {
    this.roles = roles;
    this.tokens = tokens;
    this.clock = clock;
    this.policy = policy;
  }

  /** Empty when the roles of the user ask for more than that way of signing in gives. */
  Optional<SessionRoles> rolesFor(UUID institutionId, UUID userId, SessionSource source) {
    Set<String> held = roles.find(institutionId, userId).orElseGet(Set::of);
    return source.admits(held, policy.administratorPassword())
        ? Optional.of(new SessionRoles(userId, held, source))
        : Optional.empty();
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
}
