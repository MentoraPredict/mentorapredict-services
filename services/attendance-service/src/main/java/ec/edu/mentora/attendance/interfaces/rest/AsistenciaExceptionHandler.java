package ec.edu.mentora.attendance.interfaces.rest;

import ec.edu.mentora.attendance.application.ConflictoAsistenciaException;
import ec.edu.mentora.attendance.application.RecursoNoEncontradoException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class AsistenciaExceptionHandler {

  @ExceptionHandler(ConflictoAsistenciaException.class)
  ProblemDetail conflicto(ConflictoAsistenciaException exception) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
  }

  @ExceptionHandler(RecursoNoEncontradoException.class)
  ProblemDetail noEncontrado(RecursoNoEncontradoException exception) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
  }

  @ExceptionHandler(SecurityException.class)
  ProblemDetail forbidden(SecurityException exception) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail solicitudInvalida(IllegalArgumentException exception) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
  }
}
