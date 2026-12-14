package ec.edu.mentora.aca.application;

/** An institutional unique constraint was violated. */
public class DuplicidadAcademicaException extends ConflictoAcademicoException {
  private static final long serialVersionUID = 1L;

  public DuplicidadAcademicaException(String mensaje) {
    super(mensaje);
  }
}
