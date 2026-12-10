package ec.edu.mentora.idn.application.port.out.emergency;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.SecondFactorEnrollment;
import java.time.Instant;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * One-time codes of an authenticator application. Every method fails with {@link
 * ServiceUnavailableException} when this installation has no key to protect the secrets.
 */
public interface SecondFactorPort {
  SecondFactorEnrollment enrol(UUID accountId, String accountName);

  /** The time step the code belongs to, or empty when it is not valid around that moment. */
  OptionalLong matchingStep(UUID accountId, String sealed, String code, Instant moment);
}
