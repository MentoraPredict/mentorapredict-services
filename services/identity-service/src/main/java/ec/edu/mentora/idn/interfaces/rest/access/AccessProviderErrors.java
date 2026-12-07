package ec.edu.mentora.idn.interfaces.rest.access;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** The error answers of the access provider routes. */
final class AccessProviderErrors {
  private AccessProviderErrors() {}

  static ResponseStatusException badRequest() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST);
  }

  static ResponseStatusException conflict(String reason) {
    return new ResponseStatusException(HttpStatus.CONFLICT, reason);
  }

  static ResponseStatusException unavailable() {
    return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
  }
}
