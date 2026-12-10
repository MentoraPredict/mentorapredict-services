package ec.edu.mentora.idn.interfaces.rest.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.SignInEmergencyAdministratorUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.EmergencySessionsApi;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencyCredentialsRequest;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencySessionResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import ec.edu.mentora.idn.application.port.in.emergency.EmergencySignInResult;
import java.time.ZoneOffset;
import java.util.Objects;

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

  /** The answers to an emergency sign-in. */
  private static final class EmergencySessionAnswers {
    private EmergencySessionAnswers() {}

    static ResponseEntity<EmergencySessionResponse> of(EmergencySignInResult result) {
      return switch (result.status()) {
        case SIGNED_IN -> {
          var token = Objects.requireNonNull(result.token());
          yield ResponseEntity.ok(
              new EmergencySessionResponse(
                  token.value(), "Bearer", token.expiresAt().atOffset(ZoneOffset.UTC)));
        }
        case REJECTED -> throw EmergencyRefusals.refused();
      };
    }
  }
}
