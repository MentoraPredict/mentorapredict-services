package ec.edu.mentora.aca.application;

/** The complete structure cannot be returned without exceeding its configured limit. */
public class EstructuraAcademicaExcedeLimiteException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public EstructuraAcademicaExcedeLimiteException() {
    super("Academic structure exceeds its configured record limit");
  }
}
