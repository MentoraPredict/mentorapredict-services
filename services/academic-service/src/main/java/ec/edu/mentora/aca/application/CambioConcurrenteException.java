package ec.edu.mentora.aca.application;

/** A dependency changed concurrently; the operation may be retried. */
public class CambioConcurrenteException extends ConflictoAcademicoException {
  private static final long serialVersionUID = 1L;

  public CambioConcurrenteException(String mensaje) {
    super(mensaje);
  }
}
