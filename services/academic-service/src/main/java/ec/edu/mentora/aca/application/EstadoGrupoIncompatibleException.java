package ec.edu.mentora.aca.application;

public class EstadoGrupoIncompatibleException extends ConflictoAcademicoException {
  private static final long serialVersionUID = 1L;

  public EstadoGrupoIncompatibleException() {
    super("The group state does not allow this operation");
  }
}
