package ec.edu.mentora.aud.application;

/** The storage or a dependency could not complete the operation. It can be tried again. */
public class ServiceUnavailableException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public ServiceUnavailableException(String message) {
    super(message);
  }

  public ServiceUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
