package ec.edu.mentora.aca.application;

/** The current state prevents the requested operation. */
public class EstadoAcademicoIncompatibleException extends ConflictoAcademicoException {
  private static final long serialVersionUID = 1L;

  public EstadoAcademicoIncompatibleException(String mensaje) {
    super(mensaje);
  }
}
