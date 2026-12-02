package ec.edu.mentora.idn.application.port.in;

import ec.edu.mentora.idn.application.port.out.PasswordCredentials;
import java.util.UUID;

/** Activates an emergency account once its owner proves that the second factor works. */
public interface ConfirmEmergencyActivationUseCase {

  /** The possible outcomes. */
  enum Status {
    ACTIVATED,
    REJECTED,
    UNAVAILABLE
  }

  Status execute(UUID institutionId, PasswordCredentials credentials, String code);
}
