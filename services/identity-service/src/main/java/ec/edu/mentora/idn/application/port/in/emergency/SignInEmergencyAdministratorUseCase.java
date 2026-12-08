package ec.edu.mentora.idn.application.port.in.emergency;

import ec.edu.mentora.idn.application.port.out.provider.PasswordCredentials;
import java.util.UUID;

/** Signs an emergency administrator in with password and one-time code, without anybody else. */
public interface SignInEmergencyAdministratorUseCase {
  EmergencySignInResult execute(UUID institutionId, PasswordCredentials credentials, String code);
}
