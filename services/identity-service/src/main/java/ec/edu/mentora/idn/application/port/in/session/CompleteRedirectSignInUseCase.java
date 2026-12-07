package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;

/** Receives the person back from the provider. */
public interface CompleteRedirectSignInUseCase {
  /**
   * Where to send the person: the application, with a one-time code or with {@code
   * error=access_denied}. Empty when no sign-in is waiting for that answer, so there is nowhere to
   * send them.
   *
   * @throws ServiceUnavailableException when the provider or the storage cannot answer
   */
  Optional<URI> execute(UUID institutionId, RedirectAnswer answer);
}
