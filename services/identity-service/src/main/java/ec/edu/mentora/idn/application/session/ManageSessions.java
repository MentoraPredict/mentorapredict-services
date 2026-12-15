package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.SessionUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.application.port.out.session.RefreshTokenPort;
import ec.edu.mentora.idn.application.port.out.session.UserSessionStorePort;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Exchanges the token of a session for new ones, ending the session of a token used twice, and ends
 * the session of the presented token whether or not that token had been used.
 */
@UseCase
public final class ManageSessions implements SessionUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(ManageSessions.class);
  private final UserSessionStorePort store;
  private final RefreshTokenPort tokens;
  private final SessionRenewal renewal;
  private final SessionEnding ending;

  public ManageSessions(
      UserSessionStorePort store,
      RefreshTokenPort tokens,
      SessionRenewal renewal,
      SessionEnding ending) {
    this.store = store;
    this.tokens = tokens;
    this.renewal = renewal;
    this.ending = ending;
  }

  @Override
  public SessionResult renew(UUID institutionId, String refreshToken, SessionClient client) {
    String hash = tokens.hashOf(refreshToken);
    return store.inTransaction(
        institutionId,
        () ->
            store
                .present(institutionId, hash)
                .filter(presented -> presented.session().client() == client)
                .map(presented -> renewal.of(institutionId, presented, hash))
                .orElseGet(() -> SessionResult.of(SessionResult.Status.REJECTED)));
  }

  @Override
  public void close(UUID institutionId, String refreshToken) {
    String hash = tokens.hashOf(refreshToken);
    store.inTransaction(
        institutionId,
        () -> {
          store
              .present(institutionId, hash)
              .ifPresent(
                  presented -> {
                    ending.end(institutionId, presented.session());
                    LOG.info(
                        "Session closed: userId={} sessionId={}",
                        presented.session().userId(),
                        presented.session().id());
                  });
          return Boolean.TRUE;
        });
  }
}
