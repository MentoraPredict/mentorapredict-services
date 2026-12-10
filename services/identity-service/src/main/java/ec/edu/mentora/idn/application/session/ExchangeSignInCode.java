package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.in.session.ExchangeSignInCodeUseCase;
import ec.edu.mentora.idn.application.port.in.session.ExchangeSignInCodeUseCase.CodeExchange;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.application.port.out.session.UserSessionStorePort;
import ec.edu.mentora.idn.domain.session.PendingSignIn.SignInGrant;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Opens the session a one-time code stands for, with the roles the user has at that moment. */
@UseCase
public final class ExchangeSignInCode implements ExchangeSignInCodeUseCase {
  private final OneTimeSignIns signIns;
  private final SessionIssuer sessions;
  private final SessionMethods methods;
  private final UserSessionStorePort store;

  public ExchangeSignInCode(
      OneTimeSignIns signIns,
      SessionIssuer sessions,
      SessionMethods methods,
      UserSessionStorePort store) {
    this.signIns = signIns;
    this.sessions = sessions;
    this.methods = methods;
    this.store = store;
  }

  @Override
  public SessionResult execute(UUID institutionId, CodeExchange exchange) {
    return store.inTransaction(
        institutionId,
        () ->
            signIns
                .redeem(institutionId, exchange.code())
                .filter(grant -> presentedByItsApplication(grant, exchange))
                .filter(grant -> methods.offered(institutionId, grant.source()))
                .flatMap(grant -> sessions.rolesFor(institutionId, grant.userId(), grant.source()))
                .map(
                    user ->
                        SessionResult.opened(sessions.open(institutionId, user, exchange.client())))
                .orElseGet(SessionResult::rejected));
  }

  private static boolean presentedByItsApplication(SignInGrant grant, CodeExchange exchange) {
    return grant.client() == exchange.client()
        && grant.challenge().provenBy(exchange.codeVerifier());
  }
}
