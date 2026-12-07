package ec.edu.mentora.idn.application.port.in.emergency;

import ec.edu.mentora.idn.application.port.out.provider.PasswordCredentials;
import java.util.UUID;

/**
 * Chooses the password of the first emergency administrator of an institution and gives it a second
 * factor. It needs the installation secret and works only while no emergency account is active.
 */
public interface BeginEmergencyActivationUseCase {
  EmergencyActivationResult execute(
      UUID institutionId, PasswordCredentials credentials, String activationSecret);
}
