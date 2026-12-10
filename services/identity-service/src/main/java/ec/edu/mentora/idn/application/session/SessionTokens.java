package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.IssuedSession;
import ec.edu.mentora.idn.application.port.out.session.RefreshTokenPort;
import ec.edu.mentora.idn.application.port.out.session.UserSessionStorePort;
import ec.edu.mentora.idn.application.port.out.token.AccessTokenIssuerPort;
import ec.edu.mentora.idn.domain.session.UserSession;
import ec.edu.mentora.idn.domain.token.AccessGrant;
import ec.edu.mentora.idn.domain.token.AccessGrant.SignIn;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Set;
import java.util.UUID;

/** Records the token that renews a session and signs the access token that goes with it. */
@UseCase
public final class SessionTokens {
  private final UserSessionStorePort store;
  private final RefreshTokenPort refreshTokens;
  private final AccessTokenIssuerPort accessTokens;

  public SessionTokens(
      UserSessionStorePort store,
      RefreshTokenPort refreshTokens,
      AccessTokenIssuerPort accessTokens) {
    this.store = store;
    this.refreshTokens = refreshTokens;
    this.accessTokens = accessTokens;
  }

  IssuedSession first(UUID institutionId, UserSession session, Set<String> roles) {
    RefreshTokenPort.RefreshToken token = refreshTokens.next();
    store.open(institutionId, session, token.hash());
    return issue(session, token, grant(institutionId, session, roles));
  }

  IssuedSession next(UUID institutionId, UserSession session, String usedHash, Set<String> roles) {
    RefreshTokenPort.RefreshToken token = refreshTokens.next();
    store.rotate(institutionId, session, usedHash, token.hash());
    return issue(session, token, grant(institutionId, session, roles));
  }

  private static AccessGrant grant(UUID institutionId, UserSession session, Set<String> roles) {
    return new AccessGrant(
        institutionId,
        session.userId(),
        roles,
        new SignIn(
            session.id(),
            session.source().identityProvider(),
            session.source().authenticationMethods(),
            session.client().clientId()));
  }

  private IssuedSession issue(
      UserSession session, RefreshTokenPort.RefreshToken token, AccessGrant grant) {
    return new IssuedSession(
        accessTokens.issue(grant), token.value(), session.idleUntil(), session.client());
  }
}
