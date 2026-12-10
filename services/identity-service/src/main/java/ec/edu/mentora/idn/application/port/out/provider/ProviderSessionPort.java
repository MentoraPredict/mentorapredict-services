package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;

/** Closes the sessions a person keeps open in the provider. */
public interface ProviderSessionPort extends AccessProviderPort {

  /**
   * Closes every session of the user in the provider.
   *
   * @throws ServiceUnavailableException when the provider does not confirm it
   */
  void endSessions(ProviderRef provider, String externalSubject);
}
