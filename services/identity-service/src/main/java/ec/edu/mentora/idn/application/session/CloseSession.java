package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.CloseSessionUseCase;
import ec.edu.mentora.idn.application.port.out.session.RefreshTokenPort;
import ec.edu.mentora.idn.application.port.out.session.UserSessionStorePort;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Ends the session of the presented token, whether or not that token had been used. */
@UseCase
public final class CloseSession implements CloseSessionUseCase {
  private final UserSessionStorePort store;
  private final RefreshTokenPort tokens;
  private final SessionEnding ending;

  public CloseSession(UserSessionStorePort store, RefreshTokenPort tokens, SessionEnding ending) {
    this.store = store;
    this.tokens = tokens;
    this.ending = ending;
  }

  @Override
  public Status execute(UUID institutionId, String refreshToken) {
    String hash = tokens.hashOf(refreshToken);
    try {
      return store.inTransaction(
          institutionId,
          () -> {
            store
                .present(institutionId, hash)
                .ifPresent(presented -> ending.end(institutionId, presented.session()));
            return Status.CLOSED;
          });
    } catch (IllegalStateException unavailable) {
      return Status.UNAVAILABLE;
    }
  }
}
