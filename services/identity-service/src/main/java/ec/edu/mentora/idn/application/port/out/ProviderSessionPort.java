package ec.edu.mentora.idn.application.port.out;

import ec.edu.mentora.idn.domain.ProviderRef;

/** Closes the sessions a person keeps open in the provider. */
public interface ProviderSessionPort extends AccessProviderPort {

  /**
   * Closes every session of the user in the provider.
   *
   * @throws IllegalStateException when the provider does not confirm it
   */
  void endSessions(ProviderRef provider, String externalSubject);
}
