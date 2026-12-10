package ec.edu.mentora.idn.application.port.out.authorizer;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.session.UserSession.EndedSession;
import ec.edu.mentora.idn.domain.session.UserSession.SessionRevocation.UserRevocation;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** Where the API Gateway authorizer reads the state of the installation. */
public interface AuthorizerStatePort {

  /**
   * Writes the identifier of the installation, the revocations of users and of sessions and the
   * mark that says they are complete, all at once. A later revocation already written is kept.
   *
   * @param kept how long each revocation stays, counted from its moment
   * @throws ServiceUnavailableException when it cannot be written
   */
  void publish(
      UUID institutionId,
      List<UserRevocation> revocations,
      List<EndedSession> sessions,
      Duration kept);
}
