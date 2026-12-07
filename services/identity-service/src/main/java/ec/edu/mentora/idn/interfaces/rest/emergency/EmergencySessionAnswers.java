package ec.edu.mentora.idn.interfaces.rest.emergency;

import ec.edu.mentora.idn.application.port.in.emergency.EmergencySignInResult;
import ec.edu.mentora.idn.interfaces.rest.model.EmergencySessionResponse;
import java.time.ZoneOffset;
import java.util.Objects;
import org.springframework.http.ResponseEntity;

/** The answers to an emergency sign-in. */
final class EmergencySessionAnswers {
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
      case UNAVAILABLE -> throw EmergencyRefusals.unavailable();
    };
  }
}
