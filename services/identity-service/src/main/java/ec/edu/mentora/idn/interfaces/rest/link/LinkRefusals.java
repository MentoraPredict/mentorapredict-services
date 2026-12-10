package ec.edu.mentora.idn.interfaces.rest.link;

import ec.edu.mentora.idn.domain.account.KeycloakAccount.LinkOutcome;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns the outcome of a link into its answer, telling why nothing changed. */
@RestControllerAdvice(assignableTypes = KeycloakAccountController.class)
class LinkRefusals {

  static ResponseEntity<Void> answer(LinkOutcome outcome) {
    return switch (outcome) {
      case LINKED -> ResponseEntity.noContent().build();
      case USER_NOT_FOUND, ACCOUNT_NOT_FOUND -> throw new Refused(HttpStatus.NOT_FOUND, outcome);
      case ACCOUNT_IN_USE -> throw new Refused(HttpStatus.CONFLICT, outcome);
    };
  }

  @ExceptionHandler(Refused.class)
  ProblemDetail refused(Refused refusal) {
    ProblemDetail problem = ProblemDetail.forStatus(refusal.status);
    problem.setProperty("reason", refusal.outcome.name());
    return problem;
  }

  static final class Refused extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final transient HttpStatus status;
    private final transient LinkOutcome outcome;

    Refused(HttpStatus status, LinkOutcome outcome) {
      super("The account was not linked", null, false, false);
      this.status = status;
      this.outcome = outcome;
    }
  }
}
