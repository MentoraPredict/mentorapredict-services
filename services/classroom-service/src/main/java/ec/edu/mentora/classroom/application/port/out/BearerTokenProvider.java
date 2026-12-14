package ec.edu.mentora.classroom.application.port.out;

/**
 * Access token of the current request.
 *
 * <p>The REST facade forwards the caller's token unchanged to attendance-service, which validates
 * it again and derives the institution and the roles from it. classroom-service never mints a token
 * and never forwards a tenant header.
 */
public interface BearerTokenProvider {

  /** Raw bearer token of the current request, without the {@code Bearer } prefix. */
  String actual();
}
