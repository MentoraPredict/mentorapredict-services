package ec.edu.mentora.attendance.application;

/**
 * Optimistic-concurrency failure: the client sent a version that no longer matches the stored one.
 *
 * <p>The public facade translates it to {@code 412 Precondition Failed}, as DOC-ARQ-09 §4 requires
 * for a conflicting {@code If-Match}.
 */
public final class ConflictoVersionException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ConflictoVersionException(String message) {
    super(message);
  }
}
