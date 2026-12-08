package ec.edu.mentora.idn.interfaces.rest.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.SignInEmergencyAdministratorUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.EmergencySessionsApi;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencyCredentialsRequest;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencySessionResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the emergency sign-in. Public: it is how somebody gets a token. */
@RestController
public class EmergencySessionController implements EmergencySessionsApi {
  private final SignInEmergencyAdministratorUseCase signIn;

  private final ReadInstallationUseCase installation;

  public EmergencySessionController(
      SignInEmergencyAdministratorUseCase signIn, ReadInstallationUseCase installation) {
    this.signIn = signIn;
    this.installation = installation;
  }

  @Override
  public ResponseEntity<EmergencySessionResponse> createEmergencySession(
      EmergencyCredentialsRequest request) {
    return EmergencySessionAnswers.of(
        PublicInstitution.with(
            installation,
            request.getUsername(),
            request.getPassword(),
            (institutionId, credentials) ->
                signIn.execute(institutionId, credentials, request.getCode())));
  }
}
