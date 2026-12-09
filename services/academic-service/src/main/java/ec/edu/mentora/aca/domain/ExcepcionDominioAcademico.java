package ec.edu.mentora.aca.domain;

/** Base exception for violations of academic domain invariants. */
public class ExcepcionDominioAcademico extends IllegalArgumentException {
  private static final long serialVersionUID = 1L;

  public ExcepcionDominioAcademico(String message) {
    super(message);
  }
}
