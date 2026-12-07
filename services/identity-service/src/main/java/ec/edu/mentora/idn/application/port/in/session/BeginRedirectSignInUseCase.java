package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;

/** Starts a sign-in on the page of a provider. */
public interface BeginRedirectSignInUseCase {
  /**
   * Where to send the person, or empty when the method is not offered this way or the application
   * may not be returned to.
   *
   * @throws ServiceUnavailableException when it is not configured or cannot be stored
   */
  Optional<URI> execute(UUID institutionId, RedirectSignInStart start);
}
