package ec.edu.mentora.idn.application.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.EmergencySignInResult;
import ec.edu.mentora.idn.application.port.in.emergency.SignInEmergencyAdministratorUseCase;
import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.provider.PasswordCredentials;
import ec.edu.mentora.idn.application.port.out.token.AccessTokenIssuerPort;
import ec.edu.mentora.idn.domain.emergency.EmergencyUse;
import ec.edu.mentora.idn.domain.token.AccessGrant;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Issues a token only after both factors; if no token can be signed, nothing is recorded. */
@UseCase
public final class SignInEmergencyAdministrator implements SignInEmergencyAdministratorUseCase {
  private final EmergencyAccountStorePort store;
  private final EmergencyAttempts attempts;
  private final AccessTokenIssuerPort tokens;

  public SignInEmergencyAdministrator(
      EmergencyAccountStorePort store, EmergencyAttempts attempts, AccessTokenIssuerPort tokens) {
    this.store = store;
    this.attempts = attempts;
    this.tokens = tokens;
  }

  @Override
  public EmergencySignInResult execute(
      UUID institutionId, PasswordCredentials credentials, String code) {
    try {
      return store.inTransaction(
          institutionId,
          credentials.username(),
          () ->
              attempts
                  .accept(institutionId, credentials, code, EmergencyUse.Action.SIGN_IN)
                  .map(
                      account ->
                          EmergencySignInResult.signedIn(
                              tokens.issue(
                                  AccessGrant.emergency(
                                      institutionId, account.id(), UUID.randomUUID()))))
                  .orElseGet(
                      () -> EmergencySignInResult.of(EmergencySignInResult.Status.REJECTED)));
    } catch (IllegalStateException unavailable) {
      return EmergencySignInResult.of(EmergencySignInResult.Status.UNAVAILABLE);
    }
  }
}
