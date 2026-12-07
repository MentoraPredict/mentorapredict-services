package ec.edu.mentora.idn.application.port.in.session;

import java.util.UUID;

/** Ends every session and access token of one user of an institution. */
public interface RevokeUserSessionsUseCase {

  /** Revokes the sessions of the user. Repeating the request is safe. */
  RevokeUserSessionsResult execute(UUID institutionId, UUID userId);
}
