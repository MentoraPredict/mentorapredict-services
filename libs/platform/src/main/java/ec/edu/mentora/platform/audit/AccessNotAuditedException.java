package ec.edu.mentora.platform.audit;

/** The read could not be recorded, so it must not happen. Answer with a failure, never the data. */
public final class AccessNotAuditedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public AccessNotAuditedException(Throwable cause) {
    super("The access could not be recorded, so it is denied", cause);
  }
}
