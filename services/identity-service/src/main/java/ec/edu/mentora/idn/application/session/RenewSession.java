package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.RenewSessionUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionResult;
import ec.edu.mentora.idn.application.port.in.session.SessionResult.Status;
import ec.edu.mentora.idn.application.port.out.session.RefreshTokenPort;
import ec.edu.mentora.idn.application.port.out.session.UserSessionStorePort;
import ec.edu.mentora.idn.domain.session.SessionClient;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Exchanges the token of a session for new ones, ending the session of a token used twice. */
@UseCase
public final class RenewSession implements RenewSessionUseCase {
  private final UserSessionStorePort store;
  private final RefreshTokenPort tokens;
  private final SessionRenewal renewal;

  public RenewSession(UserSessionStorePort store, RefreshTokenPort tokens, SessionRenewal renewal) {
    this.store = store;
    this.tokens = tokens;
    this.renewal = renewal;
  }

  @Override
  public SessionResult execute(UUID institutionId, String refreshToken, SessionClient client) {
    String hash = tokens.hashOf(refreshToken);
    try {
      return store.inTransaction(
          institutionId,
          () ->
              store
                  .present(institutionId, hash)
                  .filter(presented -> presented.session().client() == client)
                  .map(presented -> renewal.of(institutionId, presented, hash))
                  .orElseGet(() -> SessionResult.of(Status.REJECTED)));
    } catch (IllegalStateException unavailable) {
      return SessionResult.of(Status.UNAVAILABLE);
    }
  }
}
