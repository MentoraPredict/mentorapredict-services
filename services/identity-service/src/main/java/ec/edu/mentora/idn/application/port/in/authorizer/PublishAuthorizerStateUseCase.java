package ec.edu.mentora.idn.application.port.in.authorizer;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.UUID;

/** Brings the state of the API Gateway authorizer up to date. */
public interface PublishAuthorizerStateUseCase {

  /**
   * Publishes the identifier of the installation and the revocations that can still affect a token.
   *
   * @throws ServiceUnavailableException when the revocations cannot be read or the state cannot be
   *     written
   */
  void execute(UUID institutionId);
}
