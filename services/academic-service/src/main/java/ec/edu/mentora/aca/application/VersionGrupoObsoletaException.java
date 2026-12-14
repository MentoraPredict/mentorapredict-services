package ec.edu.mentora.aca.application;

public class VersionGrupoObsoletaException extends ConflictoAcademicoException {
  private static final long serialVersionUID = 1L;

  public VersionGrupoObsoletaException() {
    super("The group changed concurrently");
  }
}
