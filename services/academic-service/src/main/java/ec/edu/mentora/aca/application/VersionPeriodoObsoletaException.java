package ec.edu.mentora.aca.application;

/** The supplied period version no longer matches the stored version. */
public class VersionPeriodoObsoletaException extends ConflictoAcademicoException {
  private static final long serialVersionUID = 1L;

  public VersionPeriodoObsoletaException() {
    super("The academic period changed concurrently");
  }
}
