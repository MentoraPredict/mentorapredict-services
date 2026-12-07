package ec.edu.mentora.idn.interfaces.rest.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.EmergencyActivationResult;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencyEnrollmentResponse;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

/** The answers to the start of an activation. */
final class EmergencyEnrollmentAnswers {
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
      case UNAVAILABLE -> throw EmergencyRefusals.unavailable();
    };
  }
}
