package ec.edu.mentora.idn.interfaces.rest.account;

import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult;
import ec.edu.mentora.idn.interfaces.rest.model.LocalAccountResponse;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

/** The answers to the creation of a local account. */
final class LocalAccountAnswers {
  private LocalAccountAnswers() {}

  static ResponseEntity<LocalAccountResponse> of(CreateLocalAccountResult result) {
    return switch (result.status()) {
      case CREATED -> issued(HttpStatus.CREATED, result);
      case REISSUED -> issued(HttpStatus.OK, result);
      case PERSON_NOT_CONFIRMED -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
      case CONFLICT ->
          throw new ResponseStatusException(
              HttpStatus.CONFLICT, "The person already chose a password for their account");
      case UNAVAILABLE -> throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    };
  }

  private static ResponseEntity<LocalAccountResponse> issued(
      HttpStatus status, CreateLocalAccountResult result) {
    var issued = Objects.requireNonNull(result.issued());
    return ResponseEntity.status(status)
        .body(
            new LocalAccountResponse(
                issued.userId(), issued.username(), issued.temporaryPassword()));
  }
}
