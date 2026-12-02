package ec.edu.mentora.idn.interfaces.rest.role;

import ec.edu.mentora.idn.domain.role.CustomRole;
import ec.edu.mentora.idn.interfaces.rest.model.Role;
import ec.edu.mentora.idn.interfaces.rest.model.RolesResponse;
import java.util.List;
import java.util.TreeSet;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.server.ResponseStatusException;

/** Conversions and error answers of the role routes. */
final class RoleResponses {
  private RoleResponses() {}

  static Role role(CustomRole role) {
    return new Role(
        role.id(), role.name(), role.tokenValue(), List.copyOf(new TreeSet<>(role.permissions())));
  }

  static RolesResponse roles(List<CustomRole> roles) {
    return new RolesResponse(roles.stream().map(RoleResponses::role).toList());
  }

  static ResponseStatusException badRequest() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST);
  }

  static ResponseStatusException nameTaken() {
    return new ResponseStatusException(
        HttpStatus.CONFLICT, "The institution has a role with that name");
  }

  static ResponseStatusException unavailable() {
    return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
  }

  /** A problem detail that names each code that is not in the catalogue. */
  static ErrorResponseException unknownPermissions(List<String> codes) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.UNPROCESSABLE_CONTENT, "Some permissions are not in the catalogue");
    problem.setProperty("unknownPermissions", codes);
    return new ErrorResponseException(HttpStatus.UNPROCESSABLE_CONTENT, problem, null);
  }
}
