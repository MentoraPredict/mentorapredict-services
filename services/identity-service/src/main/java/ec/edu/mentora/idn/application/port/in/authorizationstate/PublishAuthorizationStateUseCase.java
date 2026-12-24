package ec.edu.mentora.idn.application.port.in.authorizationstate;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.UUID;

/** Brings the authorization state up to date. */
public interface PublishAuthorizationStateUseCase {

  /**
   * Publishes the identifier of the installation and the revocations that can still affect a token.
   *
   * @throws ServiceUnavailableException when the revocations cannot be read or the state cannot be
   *     written
   */
  void execute(UUID institutionId);
}
