package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.application.AsistenciaRemotaException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Translates the attendance-service failures into RFC 9457 problem details. */
@RestControllerAdvice
class AsistenciaExceptionHandler {

  @ExceptionHandler(AsistenciaRemotaException.class)
  ProblemDetail asistenciaRemota(AsistenciaRemotaException exception) {
    HttpStatus estado =
        switch (exception.codigo()) {
          case NO_ENCONTRADO -> HttpStatus.NOT_FOUND;
          case CONFLICTO -> HttpStatus.CONFLICT;
          case PROHIBIDO -> HttpStatus.FORBIDDEN;
          case INVALIDO -> HttpStatus.BAD_REQUEST;
          case NO_DISPONIBLE -> HttpStatus.SERVICE_UNAVAILABLE;
          case ERROR -> HttpStatus.BAD_GATEWAY;
        };
    ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, exception.getMessage());
    problema.setProperty("code", exception.codigo().name());
    return problema;
  }
}
