package ec.edu.mentora.idn.application.port.out.authorizationstate;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.session.UserSession.EndedSession;
import ec.edu.mentora.idn.domain.session.UserSession.SessionRevocation.UserRevocation;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Reads the revocations of an institution that are newer than a moment. */
public interface RecentRevocationsPort {

  /**
   * The users whose sessions were ended after that moment.
   *
   * @throws ServiceUnavailableException when they cannot be read
   */
  List<UserRevocation> revokedAfter(UUID institutionId, Instant moment);

  /**
   * The sessions ended after that moment.
   *
   * @throws ServiceUnavailableException when they cannot be read
   */
  List<EndedSession> sessionsEndedAfter(UUID institutionId, Instant moment);
}
