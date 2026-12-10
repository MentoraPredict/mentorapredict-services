package ec.edu.mentora.idn.interfaces.rest.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.BeginEmergencyActivationUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.EmergencyActivationApi;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencyActivationRequest;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencyEnrollmentResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import ec.edu.mentora.idn.application.port.in.emergency.EmergencyActivationResult;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** REST adapter that starts the first emergency account. Public: nobody can sign in yet. */
@RestController
public class EmergencyActivationController implements EmergencyActivationApi {
  private final BeginEmergencyActivationUseCase begin;

  private final ReadInstallationUseCase installation;

  public EmergencyActivationController(
      BeginEmergencyActivationUseCase begin, ReadInstallationUseCase installation) {
    this.begin = begin;
    this.installation = installation;
  }

  @Override
  public ResponseEntity<EmergencyEnrollmentResponse> beginEmergencyActivation(
      EmergencyActivationRequest request) {
    return EmergencyEnrollmentAnswers.of(
        PublicInstitution.with(
            installation,
            request.getUsername(),
            request.getPassword(),
            (institutionId, credentials) ->
                begin.execute(institutionId, credentials, request.getActivationSecret())));
  }

  /** The answers to the start of an activation. */
  private static final class EmergencyEnrollmentAnswers {
    private EmergencyEnrollmentAnswers() {}

    static ResponseEntity<EmergencyEnrollmentResponse> of(EmergencyActivationResult result) {
      return switch (result.status()) {
        case ENROLLED -> {
          var factor = Objects.requireNonNull(result.enrollment());
          yield ResponseEntity.status(201)
              .body(new EmergencyEnrollmentResponse(factor.secret(), factor.provisioningUri()));
        }
        case INVALID ->
            throw new ResponseStatusException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "The username or the password does not meet the rules");
        case REJECTED -> throw EmergencyRefusals.refused();
      };
    }
  }
}
