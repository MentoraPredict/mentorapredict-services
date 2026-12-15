package ec.edu.mentora.aca.application;

/** The requested operation is not allowed in the period's current state. */
public class EstadoPeriodoIncompatibleException extends ConflictoAcademicoException {
  private static final long serialVersionUID = 1L;

  public EstadoPeriodoIncompatibleException() {
    super("The academic period state does not allow this operation");
  }
}
