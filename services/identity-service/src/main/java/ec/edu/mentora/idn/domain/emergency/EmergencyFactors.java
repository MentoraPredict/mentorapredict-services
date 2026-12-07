package ec.edu.mentora.idn.domain.emergency;

/**
 * What proves who an emergency administrator is: the hash of the password, the second factor as it
 * is stored and the last time step whose code was used, so a code works only once.
 */
public record EmergencyFactors(String passwordHash, String sealedSecondFactor, long lastUsedStep) {

  public EmergencyFactors usedAt(long step) {
    return new EmergencyFactors(passwordHash, sealedSecondFactor, step);
  }

  /** Neither value is ever printed. */
  @Override
  public String toString() {
    return "EmergencyFactors[redacted]";
  }
}
