package ec.edu.mentora.idn.interfaces.rest.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.EmergencyAdministratorUseCase;
import ec.edu.mentora.idn.application.port.in.emergency.EmergencyAdministratorUseCase.ActivationResult;
import ec.edu.mentora.idn.application.port.in.emergency.EmergencyAdministratorUseCase.SignInResult;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.domain.account.LocalCredential.PasswordCredentials;
import ec.edu.mentora.idn.interfaces.rest.api.EmergencyActivationApi;
import ec.edu.mentora.idn.interfaces.rest.api.EmergencyConfirmationApi;
import ec.edu.mentora.idn.interfaces.rest.api.EmergencySessionsApi;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencyActivationRequest;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencyCredentialsRequest;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencyEnrollmentResponse;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencySessionResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiFunction;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST adapter of the emergency administrator: starting the first account, activating it and
 * signing in. All of it is public, since nobody can sign in yet or it is how somebody gets a token.
 * Every request runs for the institution of this installation, and row-level security still limits
 * everything to that institution.
 */
@RestController
public class EmergencyController
    implements EmergencyActivationApi, EmergencyConfirmationApi, EmergencySessionsApi {

  private final EmergencyAdministratorUseCase emergency;
  private final ReadInstallationUseCase installation;

  public EmergencyController(
      EmergencyAdministratorUseCase emergency, ReadInstallationUseCase installation) {
    this.emergency = emergency;
    this.installation = installation;
  }

  @Override
  public ResponseEntity<EmergencyEnrollmentResponse> beginEmergencyActivation(
      EmergencyActivationRequest request) {
    ActivationResult result =
        publicRequest(
            request.getUsername(),
            request.getPassword(),
            (institutionId, credentials) ->
                emergency.beginActivation(
                    institutionId, credentials, request.getActivationSecret()));
    return switch (result.status()) {
      case ENROLLED -> {
        var factor = Objects.requireNonNull(result.enrollment());
        yield ResponseEntity.status(HttpStatus.CREATED)
            .body(new EmergencyEnrollmentResponse(factor.secret(), factor.provisioningUri()));
      }
      case INVALID ->
          throw new ResponseStatusException(
              HttpStatus.UNPROCESSABLE_CONTENT,
              "The username or the password does not meet the rules");
      case REJECTED -> throw refused();
    };
  }

  @Override
  public ResponseEntity<Void> confirmEmergencyActivation(EmergencyCredentialsRequest request) {
    var status =
        publicRequest(
            request.getUsername(),
            request.getPassword(),
            (institutionId, credentials) ->
                emergency.confirmActivation(institutionId, credentials, request.getCode()));
    return switch (status) {
      case ACTIVATED -> ResponseEntity.noContent().build();
      case REJECTED -> throw refused();
    };
  }

  @Override
  public ResponseEntity<EmergencySessionResponse> createEmergencySession(
      EmergencyCredentialsRequest request) {
    SignInResult result =
        publicRequest(
            request.getUsername(),
            request.getPassword(),
            (institutionId, credentials) ->
                emergency.signIn(institutionId, credentials, request.getCode()));
    return switch (result.status()) {
      case SIGNED_IN -> {
        var token = Objects.requireNonNull(result.token());
        yield ResponseEntity.ok(
            new EmergencySessionResponse(
                token.value(), "Bearer", token.expiresAt().atOffset(ZoneOffset.UTC)));
      }
      case REJECTED -> throw refused();
    };
  }

  /** Runs a public request for the institution of this installation, erasing the password. */
  private <T> T publicRequest(
      String username, String password, BiFunction<UUID, PasswordCredentials, T> operation) {
    UUID institutionId = installation.institutionId();
    TenantContext.set(institutionId);
    try (PasswordCredentials credentials =
        new PasswordCredentials(username, password.toCharArray())) {
      return operation.apply(institutionId, credentials);
    } finally {
      TenantContext.clear();
    }
  }

  /** Every refusal of an emergency route looks the same. */
  private static ResponseStatusException refused() {
    return new ResponseStatusException(HttpStatus.UNAUTHORIZED);
  }
}
