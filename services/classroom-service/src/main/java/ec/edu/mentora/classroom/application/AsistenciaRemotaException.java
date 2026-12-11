package ec.edu.mentora.classroom.application;

/** Failure reported by attendance-service, already translated from the gRPC status. */
public final class AsistenciaRemotaException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final Codigo codigo;

  public AsistenciaRemotaException(Codigo codigo, String message) {
    super(message);
    this.codigo = codigo;
  }

  public Codigo codigo() {
    return codigo;
  }

  /** Stable failure classes the REST facade maps to HTTP statuses. */
  public enum Codigo {
    NO_ENCONTRADO,
    CONFLICTO,
    PRECONDICION,
    PROHIBIDO,
    INVALIDO,
    NO_DISPONIBLE,
    ERROR
  }
}
