package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.ProviderRef;

/**
 * Creates and disables users in a provider that allows it. Linking a user that already exists never
 * depends on this port.
 */
public interface UserProvisioningPort extends AccessProviderPort {

  /**
   * Creates the user, or recognises the one a previous attempt created.
   *
   * @throws ServiceUnavailableException when the provider cannot give an answer
   */
  ProvisioningOutcome ensureUser(ProviderRef provider, NewUser user);

  /**
   * Whether that user of the provider is still the one of this person. It changes nothing.
   *
   * @throws ServiceUnavailableException when the provider cannot give an answer
   */
  boolean holds(ProviderRef provider, NewUser user, String externalSubject);

  /**
   * Prevents the user from signing in with this provider.
   *
   * @throws ServiceUnavailableException when the provider does not confirm it
   */
  void disableUser(ProviderRef provider, String externalSubject);
}
