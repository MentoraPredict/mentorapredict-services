package ec.edu.mentora.idn.interfaces.rest.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.SignInEmergencyAdministratorUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.EmergencySessionsApi;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencyCredentialsRequest;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencySessionResponse;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the emergency sign-in. Public: it is how somebody gets a token. */
@RestController
public class EmergencySessionController implements EmergencySessionsApi {
  private final SignInEmergencyAdministratorUseCase signIn;

  public EmergencySessionController(SignInEmergencyAdministratorUseCase signIn) {
    this.signIn = signIn;
  }

  @Override
  public ResponseEntity<EmergencySessionResponse> createEmergencySession(
      UUID institutionId, EmergencyCredentialsRequest request) {
    return EmergencySessionAnswers.of(
        PublicInstitution.with(
            institutionId,
            request.getUsername(),
            request.getPassword(),
            credentials -> signIn.execute(institutionId, credentials, request.getCode())));
  }
}
