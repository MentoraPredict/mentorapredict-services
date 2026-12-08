package ec.edu.mentora.idn.application.port.in.emergency;

import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorEnrollment;
import org.jspecify.annotations.Nullable;

/** Outcome of starting the activation of an emergency account. */
public record EmergencyActivationResult(
    Status status, @Nullable SecondFactorEnrollment enrollment) {

  /** The possible outcomes. */
  public enum Status {
    ENROLLED,
    INVALID,
    REJECTED,
    UNAVAILABLE
  }

  public static EmergencyActivationResult enrolled(SecondFactorEnrollment enrollment) {
    return new EmergencyActivationResult(Status.ENROLLED, enrollment);
  }

  public static EmergencyActivationResult of(Status status) {
    return new EmergencyActivationResult(status, null);
  }
}
