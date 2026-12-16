package ec.edu.mentora.idn.interfaces.rest;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** What every route answers when something the service depends on is down. */
@RestControllerAdvice
class ApiErrors {
  private static final Logger LOG = LoggerFactory.getLogger(ApiErrors.class);

  /** The answer gives no reason; the log keeps the message, which never carries request data. */
  @ExceptionHandler(ServiceUnavailableException.class)
  ProblemDetail unavailable(ServiceUnavailableException failure) {
    Throwable cause = failure.getCause();
    LOG.warn(
        "Service unavailable: {} cause={}",
        failure.getMessage(),
        cause == null ? "none" : cause.getClass().getSimpleName());
    return ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
  }
}
