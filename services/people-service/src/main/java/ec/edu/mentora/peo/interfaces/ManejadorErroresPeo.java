package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ManejadorErroresPeo {
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ProblemDetail cuerpoInvalido() {
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed");
  }

  @ExceptionHandler(PersonaNoEncontradaException.class)
  public ProblemDetail noEncontrada() {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.NOT_FOUND, "The requested resource was not found in this institution");
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ProblemDetail solicitudInvalida() {
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed");
  }

  @ExceptionHandler(ArithmeticException.class)
  public ProblemDetail paginacionInvalida() {
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Pagination is out of range");
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ProblemDetail conflicto() {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.CONFLICT, "The request conflicts with an existing institutional record");
  }
}
