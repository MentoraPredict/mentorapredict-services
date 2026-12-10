package ec.edu.mentora.idn.application.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.EmergencyAdministratorUseCase;
import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.token.AccessTokenIssuerPort;
import ec.edu.mentora.idn.domain.account.LocalCredential.PasswordCredentials;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUse;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUsername;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.PasswordPolicy;
import ec.edu.mentora.idn.domain.token.AccessGrant;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Arrays;
import java.util.UUID;

/**
 * Starts the first emergency account of the institution with the installation secret, activates it
 * when password and code are right, and issues a token only after both factors. If no token can be
 * signed, nothing is recorded.
 */
@UseCase
public final class ManageEmergencyAdministrator implements EmergencyAdministratorUseCase {

  private final EmergencyAccountStorePort store;
  private final EmergencyEnrolment enrolment;
  private final EmergencyAttempts attempts;
  private final AccessTokenIssuerPort tokens;

  public ManageEmergencyAdministrator(
      EmergencyAccountStorePort store,
      EmergencyEnrolment enrolment,
      EmergencyAttempts attempts,
      AccessTokenIssuerPort tokens) {
    this.store = store;
    this.enrolment = enrolment;
    this.attempts = attempts;
    this.tokens = tokens;
  }

  @Override
  public ActivationResult beginActivation(
      UUID institutionId, PasswordCredentials credentials, String activationSecret) {
    EmergencyUsername username = EmergencyUsername.read(credentials.username()).orElse(null);
    char[] password = credentials.password();
    try {
      if (username == null || !PasswordPolicy.acceptable(password)) {
        return ActivationResult.of(ActivationStatus.INVALID);
      }
      return store.inTransaction(
          institutionId,
          username.value(),
          () -> {
            if (enrolment.mayStart(institutionId, activationSecret)) {
              return ActivationResult.enrolled(enrolment.enrol(institutionId, username, password));
            }
            enrolment.refuse(institutionId, username);
            return ActivationResult.of(ActivationStatus.REJECTED);
          });
    } finally {
      Arrays.fill(password, '\0');
    }
  }

  @Override
  public ConfirmationStatus confirmActivation(
      UUID institutionId, PasswordCredentials credentials, String code) {
    return store.inTransaction(
        institutionId,
        credentials.username(),
        () ->
            attempts
                    .accept(institutionId, credentials, code, EmergencyUse.Action.ACTIVATE)
                    .isPresent()
                ? ConfirmationStatus.ACTIVATED
                : ConfirmationStatus.REJECTED);
  }

  @Override
  public SignInResult signIn(UUID institutionId, PasswordCredentials credentials, String code) {
    return store.inTransaction(
        institutionId,
        credentials.username(),
        () ->
            attempts
                .accept(institutionId, credentials, code, EmergencyUse.Action.SIGN_IN)
                .map(
                    account ->
                        SignInResult.signedIn(
                            tokens.issue(
                                AccessGrant.emergency(
                                    institutionId, account.id(), UUID.randomUUID()))))
                .orElseGet(() -> SignInResult.of(SignInStatus.REJECTED)));
  }
}
