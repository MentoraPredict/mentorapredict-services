package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.net.URI;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Where providers send people back to this service, and the only addresses of the applications a
 * person may be returned to afterwards.
 */
public record RedirectSignInSettings(@Nullable URI callback, Set<URI> returnAddresses) {
  public RedirectSignInSettings {
    returnAddresses = Set.copyOf(returnAddresses);
  }

  /**
   * The address of this service the providers know.
   *
   * @throws ServiceUnavailableException when none is configured
   */
  public URI requiredCallback() {
    if (callback == null) {
      throw new ServiceUnavailableException("Sign-in with a provider is not configured");
    }
    return callback;
  }

  public boolean mayReturnTo(URI address) {
    return returnAddresses.contains(address);
  }
}
