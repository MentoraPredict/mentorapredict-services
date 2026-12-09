package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.ProviderRef;

/** Signs in by sending the person to the page of the provider, which sees the password. */
public interface RedirectSignInPort extends AccessProviderPort {

  /**
   * Where to send the person to sign in.
   *
   * @throws ServiceUnavailableException when the provider is not set up or cannot be reached
   */
  RedirectStart start(ProviderRef provider, SignInRequest request);

  /**
   * Checks what the person brought back from the provider.
   *
   * @throws ServiceUnavailableException when the provider cannot give an answer
   */
  SignInOutcome complete(ProviderRef provider, RedirectReturn answer);
}
