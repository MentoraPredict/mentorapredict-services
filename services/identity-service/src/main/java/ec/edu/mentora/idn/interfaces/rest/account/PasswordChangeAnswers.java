package ec.edu.mentora.idn.interfaces.rest.account;

import ec.edu.mentora.idn.application.port.in.account.ChangePasswordUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

/** The answers to a change of password. */
final class PasswordChangeAnswers {
  private PasswordChangeAnswers() {}

  static ResponseEntity<Void> of(ChangePasswordUseCase.Status status) {
    return switch (status) {
      case CHANGED -> ResponseEntity.noContent().build();
      case REJECTED ->
          throw new ResponseStatusException(
              HttpStatus.FORBIDDEN, "The password cannot be changed with these credentials");
      case PASSWORD_NOT_ACCEPTABLE ->
          throw new ResponseStatusException(
              HttpStatus.UNPROCESSABLE_CONTENT, "The new password does not meet the rules");
      case UNAVAILABLE -> throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    };
  }
}
