package ec.edu.mentora.aca.application;

/** A state transition or concurrent change conflicts with the current academic data. */
public class ConflictoAcademicoException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public ConflictoAcademicoException(String mensaje) {
    super(mensaje);
  }
}
