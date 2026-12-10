package ec.edu.mentora.authz.domain.decision;

/** Ends the evaluation of a request that cannot go through. It never carries the token. */
public final class RefusalException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  private final Reason reason;

  public RefusalException(Reason reason) {
    super(reason.name());
    this.reason = reason;
  }

  public RefusalException(Reason reason, Throwable cause) {
    super(reason.name(), cause);
    this.reason = reason;
  }

  public Reason reason() {
    return reason;
  }
}
