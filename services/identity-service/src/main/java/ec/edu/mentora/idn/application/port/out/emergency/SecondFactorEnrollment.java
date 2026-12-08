package ec.edu.mentora.idn.application.port.out.emergency;

/**
 * A new second factor: how it is stored, and what its owner types or scans into an authenticator
 * application. It is shown once.
 */
public record SecondFactorEnrollment(String sealed, String secret, String provisioningUri) {
  @Override
  public String toString() {
    return "SecondFactorEnrollment[redacted]";
  }
}
