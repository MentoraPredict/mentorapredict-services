package ec.edu.mentora.peo.application.port.out;

/** Sanitized failure exposed by the academic port. */
public final class AcademiaException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public enum Reason {
    INVALID_INPUT,
    UNAUTHENTICATED,
    FORBIDDEN,
    NOT_FOUND,
    CONFLICT,
    UNAVAILABLE,
    DEADLINE,
    INTERNAL
  }

  private final Reason reason;

  public AcademiaException(Reason reason) {
    super("Academic service failure: " + reason);
    this.reason = reason;
  }

  public Reason reason() {
    return reason;
  }
}
