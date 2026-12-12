package ec.edu.mentora.aud.interfaces.rest;

import ec.edu.mentora.aud.application.ServiceUnavailableException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns the failures of the use cases into RFC 9457 problems. */
@RestControllerAdvice
class ApiErrors {

  /** A filter, a cursor or a limit the use cases refuse. */
  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail invalid(IllegalArgumentException failure) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, failure.getMessage());
    problem.setTitle("Invalid request");
    return problem;
  }

  /** A parameter outside what the contract allows, such as a limit above 200. */
  @ExceptionHandler(ConstraintViolationException.class)
  ProblemDetail outsideTheContract(ConstraintViolationException failure) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "A parameter is not valid.");
    problem.setTitle("Invalid request");
    return problem;
  }

  /** The storage failed in a way that trying again may fix. */
  @ExceptionHandler(ServiceUnavailableException.class)
  ProblemDetail unavailable(ServiceUnavailableException failure) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.SERVICE_UNAVAILABLE, "The operation could not be completed. Try again.");
    problem.setTitle("Service unavailable");
    return problem;
  }
}
