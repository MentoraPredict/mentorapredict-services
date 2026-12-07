package ec.edu.mentora.idn.interfaces.rest.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.ConfirmEmergencyActivationUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.EmergencyConfirmationApi;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencyCredentialsRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter that activates an emergency account. Public: it cannot sign in yet. */
@RestController
public class EmergencyConfirmationController implements EmergencyConfirmationApi {
  private final ConfirmEmergencyActivationUseCase confirm;

  private final ReadInstallationUseCase installation;

  public EmergencyConfirmationController(
      ConfirmEmergencyActivationUseCase confirm, ReadInstallationUseCase installation) {
    this.confirm = confirm;
    this.installation = installation;
  }

  @Override
  public ResponseEntity<Void> confirmEmergencyActivation(EmergencyCredentialsRequest request) {
    ConfirmEmergencyActivationUseCase.Status status =
        PublicInstitution.with(
            installation,
            request.getUsername(),
            request.getPassword(),
            (institutionId, credentials) ->
                confirm.execute(institutionId, credentials, request.getCode()));
    return switch (status) {
      case ACTIVATED -> ResponseEntity.noContent().build();
      case REJECTED -> throw EmergencyRefusals.refused();
      case UNAVAILABLE -> throw EmergencyRefusals.unavailable();
    };
  }
}
