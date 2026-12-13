package ec.edu.mentora.aca.application;

/** Active dependent records prevent the requested operation. */
public class DependenciasActivasException extends ConflictoAcademicoException {
  private static final long serialVersionUID = 1L;

  public DependenciasActivasException(String mensaje) {
    super(mensaje);
  }
}
