package ec.edu.mentora.attendance.application;

public final class ConflictoAsistenciaException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ConflictoAsistenciaException(String message) {
    super(message);
  }
}
