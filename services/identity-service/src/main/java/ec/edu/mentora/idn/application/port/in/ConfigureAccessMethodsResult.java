package ec.edu.mentora.idn.application.port.in;

/** Outcome of saving the access methods of an institution. */
public record ConfigureAccessMethodsResult(Status status) {
  public enum Status {
    SAVED,
    /** The list repeats a method or leaves one out. */
    INVALID,
    /** No method would stay enabled. */
    LAST_ACTIVE_METHOD,
    /** The change enables a method that is not available. */
    METHOD_UNAVAILABLE,
    UNAVAILABLE
  }
}
