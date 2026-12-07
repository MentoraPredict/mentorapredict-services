package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.ProviderRef;
import ec.edu.mentora.idn.domain.account.PasswordCredentials;

/** Signs in with a password that identity-service receives and has checked. */
public interface PasswordSignInPort extends AccessProviderPort {

  /**
   * Checks the credentials. The password is never stored or logged.
   *
   * @throws ServiceUnavailableException when the provider cannot give an answer
   */
  SignInOutcome verify(ProviderRef provider, PasswordCredentials credentials);
}
