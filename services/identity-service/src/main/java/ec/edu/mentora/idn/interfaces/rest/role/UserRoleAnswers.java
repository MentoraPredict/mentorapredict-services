package ec.edu.mentora.idn.interfaces.rest.role;

import ec.edu.mentora.idn.application.port.in.role.UserRolesResult;
import ec.edu.mentora.idn.interfaces.rest.model.UserRolesResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

/** The answer each outcome of a user role request gets. */
final class UserRoleAnswers {
  private UserRoleAnswers() {}

  static ResponseEntity<UserRolesResponse> of(UUID userId, UserRolesResult result) {
    return switch (result.status()) {
      case DONE -> ResponseEntity.ok(new UserRolesResponse(userId, result.roles()));
      case UNKNOWN_ROLE ->
          throw new ResponseStatusException(
              HttpStatus.UNPROCESSABLE_CONTENT, "The institution has no such role");
      case USER_NOT_FOUND -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
      case UNAVAILABLE -> throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    };
  }
}
