package ec.edu.mentora.content.interfaces.rest;

import ec.edu.mentora.content.application.ArchivoEnCuarentenaException;
import ec.edu.mentora.content.application.VersionDesactualizadaException;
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
class ContenidoExceptionHandler {

  @ExceptionHandler(NotFoundException.class)
  ProblemDetail noEncontrado(NotFoundException exception) {
    return problema(HttpStatus.NOT_FOUND, exception.code(), exception.getMessage());
  }

  @ExceptionHandler(ConflictException.class)
  ProblemDetail conflicto(ConflictException exception) {
    return problema(HttpStatus.CONFLICT, exception.code(), exception.getMessage());
  }

  @ExceptionHandler(ArchivoEnCuarentenaException.class)
  ProblemDetail archivoEnCuarentena(ArchivoEnCuarentenaException exception) {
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
        "CNT-CONFLICTO",
        "The request conflicts with the current state of the resource");
  }

  @ExceptionHandler(AccessDeniedException.class)
  ProblemDetail prohibido(AccessDeniedException exception) {
    return problema(HttpStatus.FORBIDDEN, "CNT-PROHIBIDO", exception.getMessage());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail argumentoInvalido(IllegalArgumentException exception) {
    return problema(HttpStatus.BAD_REQUEST, "CNT-VALIDACION", exception.getMessage());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ProblemDetail cuerpoInvalido(MethodArgumentNotValidException exception) {
    ProblemDetail problema =
        problema(
            HttpStatus.BAD_REQUEST,
            "CNT-VALIDACION",
            "The request body does not satisfy the contract");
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
    problema.setType(java.net.URI.create("urn:mentora:cnt:problem:" + codigo));
    problema.setProperty("code", codigo);
    CorrelationContext.current().ifPresent(valor -> problema.setProperty("correlationId", valor));
    return problema;
  }
}
