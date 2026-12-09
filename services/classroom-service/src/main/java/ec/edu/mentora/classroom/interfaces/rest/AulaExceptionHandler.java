package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.DomainException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.error.ValidationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns application errors into RFC 9457 problem details. */
@RestControllerAdvice
class AulaExceptionHandler {

  @ExceptionHandler(NotFoundException.class)
  ProblemDetail noEncontrado(NotFoundException exception) {
    return problema(HttpStatus.NOT_FOUND, exception);
  }

  @ExceptionHandler(ConflictException.class)
  ProblemDetail conflicto(ConflictException exception) {
    return problema(HttpStatus.CONFLICT, exception);
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ProblemDetail restriccion(DataIntegrityViolationException exception) {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.CONFLICT, "The request conflicts with the current state of the resource");
  }

  @ExceptionHandler(ValidationException.class)
  ProblemDetail invalido(ValidationException exception) {
    return problema(HttpStatus.BAD_REQUEST, exception);
  }

  @ExceptionHandler(AccessDeniedException.class)
  ProblemDetail prohibido(AccessDeniedException exception) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail argumentoInvalido(IllegalArgumentException exception) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ProblemDetail cuerpoInvalido(MethodArgumentNotValidException exception) {
    ProblemDetail problema =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "The request body does not satisfy the contract");
    problema.setProperty(
        "errors",
        exception.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .toList());
    return problema;
  }

  private static ProblemDetail problema(HttpStatus estado, DomainException exception) {
    ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, exception.getMessage());
    problema.setProperty("code", exception.code());
    return problema;
  }
}
