package ec.edu.mentora.tenant.interfaces.rest;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * What every route answers when a rule refuses a request or something the service needs is down.
 */
@RestControllerAdvice
class ApiErrors {
  private static final Logger LOG = LoggerFactory.getLogger(ApiErrors.class);

  /**
   * The body is written here, field by field, so that {@code code} and {@code modules} are always
   * at the top level, next to {@code status} and {@code detail}, as the contract says.
   */
  @ExceptionHandler(RuleRejection.class)
  ResponseEntity<Map<String, Object>> refused(RuleRejection rejection) {
    HttpStatus status = rejection.status();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("type", "about:blank");
    body.put("title", status.getReasonPhrase());
    body.put("status", status.value());
    body.put("detail", rejection.getMessage());
    body.put("code", rejection.code());
    if (!rejection.modules().isEmpty()) {
      body.put("modules", rejection.modules());
    }
    return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
  }

  /** The answer gives no reason; the log keeps the message, which never carries request data. */
  @ExceptionHandler(ServiceUnavailableException.class)
  ProblemDetail unavailable(ServiceUnavailableException failure) {
    LOG.warn("Service unavailable: {}", failure.getMessage());
    return ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
  }
}
