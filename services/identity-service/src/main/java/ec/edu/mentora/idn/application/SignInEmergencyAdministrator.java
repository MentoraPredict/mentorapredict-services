package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.EmergencySignInResult;
import ec.edu.mentora.idn.application.port.in.SignInEmergencyAdministratorUseCase;
import ec.edu.mentora.idn.application.port.out.AccessTokenIssuerPort;
import ec.edu.mentora.idn.application.port.out.EmergencyAccountStore;
import ec.edu.mentora.idn.application.port.out.PasswordCredentials;
import ec.edu.mentora.idn.domain.AccessGrant;
import ec.edu.mentora.idn.domain.EmergencyUse;
import java.util.UUID;

/** Issues a token only after both factors; if no token can be signed, nothing is recorded. */
public final class SignInEmergencyAdministrator implements SignInEmergencyAdministratorUseCase {
  private final EmergencyAccountStore store;
  private final EmergencyAttempts attempts;
  private final AccessTokenIssuerPort tokens;

  public SignInEmergencyAdministrator(
      EmergencyAccountStore store, EmergencyAttempts attempts, AccessTokenIssuerPort tokens) {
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
