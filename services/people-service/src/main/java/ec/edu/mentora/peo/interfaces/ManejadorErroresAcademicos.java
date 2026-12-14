package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.peo.application.port.out.AcademiaException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Does not reveal upstream exception descriptions or authentication details. */
@RestControllerAdvice(assignableTypes = AcademicoController.class)
public class ManejadorErroresAcademicos {
  @ExceptionHandler(AcademiaException.class)
  public ProblemDetail fallaAcademica(AcademiaException exception) {
    HttpStatus status =
        switch (exception.reason()) {
          case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
          case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
          case FORBIDDEN -> HttpStatus.FORBIDDEN;
          case NOT_FOUND -> HttpStatus.NOT_FOUND;
          case CONFLICT -> HttpStatus.CONFLICT;
          case UNAVAILABLE, DEADLINE -> HttpStatus.SERVICE_UNAVAILABLE;
          case INTERNAL -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    return ProblemDetail.forStatusAndDetail(status, "Academic request could not be completed");
  }
}
