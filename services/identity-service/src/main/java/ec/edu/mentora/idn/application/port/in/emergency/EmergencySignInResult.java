package ec.edu.mentora.idn.application.port.in.emergency;

import ec.edu.mentora.idn.application.port.out.token.IssuedAccessToken;
import org.jspecify.annotations.Nullable;

/** Outcome of an emergency sign-in. A refusal never says which part was wrong. */
public record EmergencySignInResult(Status status, @Nullable IssuedAccessToken token) {

  /** The possible outcomes. */
  public enum Status {
    SIGNED_IN,
    REJECTED,
    UNAVAILABLE
  }

  public static EmergencySignInResult signedIn(IssuedAccessToken token) {
    return new EmergencySignInResult(Status.SIGNED_IN, token);
  }

  public static EmergencySignInResult of(Status status) {
    return new EmergencySignInResult(status, null);
  }
}
