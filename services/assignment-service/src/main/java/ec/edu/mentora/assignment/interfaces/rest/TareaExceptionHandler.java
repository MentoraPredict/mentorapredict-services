package ec.edu.mentora.assignment.interfaces.rest;

import ec.edu.mentora.assignment.application.VersionDesactualizadaException;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.error.ValidationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns application errors into RFC 9457 problem details with a stable code. */
@RestControllerAdvice
class TareaExceptionHandler {

  @ExceptionHandler(NotFoundException.class)
  ProblemDetail noEncontrado(NotFoundException exception) {
    return problema(HttpStatus.NOT_FOUND, exception.code(), exception.getMessage());
  }

  @ExceptionHandler(ConflictException.class)
  ProblemDetail conflicto(ConflictException exception) {
    return problema(HttpStatus.CONFLICT, exception.code(), exception.getMessage());
  }

  @ExceptionHandler(VersionDesactualizadaException.class)
  ProblemDetail versionDesactualizada(VersionDesactualizadaException exception) {
    return problema(HttpStatus.PRECONDITION_FAILED, exception.code(), exception.getMessage());
  }

  @ExceptionHandler(ValidationException.class)
  ProblemDetail invalido(ValidationException exception) {
    return problema(HttpStatus.BAD_REQUEST, exception.code(), exception.getMessage());
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ProblemDetail restriccion(DataIntegrityViolationException exception) {
    return problema(
        HttpStatus.CONFLICT,
        "ASG-CONFLICTO",
        "La solicitud entra en conflicto con el estado actual del recurso");
  }

  @ExceptionHandler(AccessDeniedException.class)
  ProblemDetail prohibido(AccessDeniedException exception) {
    return problema(HttpStatus.FORBIDDEN, "ASG-PROHIBIDO", exception.getMessage());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail argumentoInvalido(IllegalArgumentException exception) {
    return problema(HttpStatus.BAD_REQUEST, "ASG-VALIDACION", exception.getMessage());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ProblemDetail cuerpoInvalido(MethodArgumentNotValidException exception) {
    ProblemDetail problema =
        problema(
            HttpStatus.BAD_REQUEST,
            "ASG-VALIDACION",
            "El cuerpo de la solicitud no cumple el contrato");
    problema.setProperty(
        "errors",
        exception.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .toList());
    return problema;
  }

  private static ProblemDetail problema(HttpStatus estado, String codigo, String detalle) {
    ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, detalle);
    problema.setTitle(estado.getReasonPhrase());
    problema.setType(java.net.URI.create("urn:mentora:asg:problem:" + codigo));
    problema.setProperty("code", codigo);
    CorrelationContext.current().ifPresent(valor -> problema.setProperty("correlationId", valor));
    return problema;
  }
}
