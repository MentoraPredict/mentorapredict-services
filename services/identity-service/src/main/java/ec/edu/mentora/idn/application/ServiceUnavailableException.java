package ec.edu.mentora.idn.application;

/**
 * Something the service depends on cannot answer: the database, Keycloak, Valkey, Kafka, RabbitMQ
 * or a key that is not configured. Repeating the request later may work. Any other failure is a
 * programming error and is not reported as this one.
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
