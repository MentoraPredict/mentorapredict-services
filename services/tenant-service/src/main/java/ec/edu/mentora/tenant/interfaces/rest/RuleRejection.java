package ec.edu.mentora.tenant.interfaces.rest;

import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * A request that a rule of the service refuses. {@link ApiErrors} turns it into the body of the
 * contract: {@code code} and, when there are any, {@code modules}, both at the top level.
 */
final class RuleRejection extends RuntimeException {
  private static final long serialVersionUID = 1L;

  private final HttpStatus status;
  private final String code;
  private final ArrayList<String> modules;

  /**
   * Creates the rejection.
   *
   * @param status HTTP status of the answer
   * @param code what the contract calls the reason, such as {@code MANDATORY_MODULE}
   * @param detail a sentence for people; it never carries request data
   * @param modules the modules that explain the reason, or none
   */
  RuleRejection(HttpStatus status, String code, String detail, List<String> modules) {
    super(detail);
    this.status = status;
    this.code = code;
    this.modules = new ArrayList<>(modules);
  }

  HttpStatus status() {
    return status;
  }

  String code() {
    return code;
  }

  List<String> modules() {
    return List.copyOf(modules);
  }
}
