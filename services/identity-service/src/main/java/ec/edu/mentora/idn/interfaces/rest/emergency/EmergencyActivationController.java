package ec.edu.mentora.idn.interfaces.rest.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.BeginEmergencyActivationUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.EmergencyActivationApi;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencyActivationRequest;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencyEnrollmentResponse;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter that starts the first emergency account. Public: nobody can sign in yet. */
@RestController
public class EmergencyActivationController implements EmergencyActivationApi {
  private final BeginEmergencyActivationUseCase begin;

  public EmergencyActivationController(BeginEmergencyActivationUseCase begin) {
    this.begin = begin;
  }

  @Override
  public ResponseEntity<EmergencyEnrollmentResponse> beginEmergencyActivation(
      UUID institutionId, EmergencyActivationRequest request) {
    return EmergencyEnrollmentAnswers.of(
        PublicInstitution.with(
            institutionId,
            request.getUsername(),
            request.getPassword(),
            credentials ->
                begin.execute(institutionId, credentials, request.getActivationSecret())));
  }
}
