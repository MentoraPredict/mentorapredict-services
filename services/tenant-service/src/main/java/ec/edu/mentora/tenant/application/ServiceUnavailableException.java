package ec.edu.mentora.tenant.application;

/**
 * Something the service depends on cannot answer: the database, Valkey, or the installation that
 * identity-service has not published yet. Repeating the request later may work. Any other failure
 * is a programming error and is not reported as this one.
 */
public class ServiceUnavailableException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public ServiceUnavailableException(String message) {
    super(message);
  }

  public ServiceUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
