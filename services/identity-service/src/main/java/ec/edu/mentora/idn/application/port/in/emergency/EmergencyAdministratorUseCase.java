package ec.edu.mentora.idn.application.port.in.emergency;

import ec.edu.mentora.idn.domain.account.LocalCredential.PasswordCredentials;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.SecondFactorEnrollment;
import ec.edu.mentora.idn.domain.token.AccessGrant.IssuedAccessToken;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The emergency administrator of an institution, who needs nobody else: choosing the password and
 * the second factor with the installation secret, activating the account once the second factor
 * works, and signing in with password and one-time code.
 */
public interface EmergencyAdministratorUseCase {

  /**
   * Chooses the password of the first emergency administrator and gives it a second factor. It
   * needs the installation secret and works only while no emergency account is active.
   */
  ActivationResult beginActivation(
      UUID institutionId, PasswordCredentials credentials, String activationSecret);

  /** Activates the account once its owner proves that the second factor works. */
  ConfirmationStatus confirmActivation(
      UUID institutionId, PasswordCredentials credentials, String code);

  /** Signs in with password and one-time code. A refusal never says which part was wrong. */
  SignInResult signIn(UUID institutionId, PasswordCredentials credentials, String code);

  /** Outcome of starting the activation of an emergency account. */
  record ActivationResult(ActivationStatus status, @Nullable SecondFactorEnrollment enrollment) {

    public static ActivationResult enrolled(SecondFactorEnrollment enrollment) {
      return new ActivationResult(ActivationStatus.ENROLLED, enrollment);
    }

    public static ActivationResult of(ActivationStatus status) {
      return new ActivationResult(status, null);
    }
  }

  /** The possible outcomes of starting an activation. */
  enum ActivationStatus {
    ENROLLED,
    INVALID,
    REJECTED
  }

  /** The possible outcomes of confirming an activation. */
  enum ConfirmationStatus {
    ACTIVATED,
    REJECTED
  }

  /** Outcome of an emergency sign-in. */
  record SignInResult(SignInStatus status, @Nullable IssuedAccessToken token) {

    public static SignInResult signedIn(IssuedAccessToken token) {
      return new SignInResult(SignInStatus.SIGNED_IN, token);
    }

    public static SignInResult of(SignInStatus status) {
      return new SignInResult(status, null);
    }
  }

  /** The possible outcomes of an emergency sign-in. */
  enum SignInStatus {
    SIGNED_IN,
    REJECTED
  }
}
