package ec.edu.mentora.idn.interfaces.rest.emergency;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Every refusal of an emergency route looks the same. */
final class EmergencyRefusals {
  private EmergencyRefusals() {}

  static ResponseStatusException refused() {
    return new ResponseStatusException(HttpStatus.UNAUTHORIZED);
  }

  static ResponseStatusException unavailable() {
    return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
  }
}
