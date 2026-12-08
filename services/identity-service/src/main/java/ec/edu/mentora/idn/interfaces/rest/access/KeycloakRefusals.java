package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.application.port.in.access.KeycloakChangeResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns the result of a change into its answer, telling why nothing changed. */
@RestControllerAdvice(assignableTypes = KeycloakConfigurationController.class)
class KeycloakRefusals {

  static ResponseEntity<Void> answer(KeycloakChangeResult result) {
    return switch (result) {
      case KeycloakChangeResult.Accepted accepted -> ResponseEntity.noContent().build();
      case KeycloakChangeResult.Refused refused ->
          throw new Unchanged(HttpStatus.UNPROCESSABLE_CONTENT, "reason", refused.problem().name());
      case KeycloakChangeResult.ConfirmationNeeded needed ->
          throw new Unchanged(
              HttpStatus.CONFLICT, "accountsThatStopWorking", needed.accountsThatStopWorking());
    };
  }

  @ExceptionHandler(Unchanged.class)
  ProblemDetail unchanged(Unchanged refusal) {
    ProblemDetail problem = ProblemDetail.forStatus(refusal.status);
    problem.setProperty(refusal.property, refusal.value);
    return problem;
  }

  static final class Unchanged extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final transient HttpStatus status;
    private final transient String property;
    private final transient Object value;

    Unchanged(HttpStatus status, String property, Object value) {
      super("The Keycloak configuration did not change", null, false, false);
      this.status = status;
      this.property = property;
      this.value = value;
    }
  }
}
