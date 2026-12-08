package ec.edu.mentora.idn.application.port.out.session;

import ec.edu.mentora.idn.domain.session.SessionRevocation;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Keeps the moment up to which the sessions of each user of an institution were ended. */
public interface SessionRevocationStorePort {

  /**
   * Records a revocation and its pending event in one transaction. A later moment already stored is
   * kept.
   *
   * @return the revocation in force, or empty when the institution has no such user
   * @throws IllegalStateException when it cannot be stored
   */
  Optional<SessionRevocation> revoke(UUID institutionId, UUID userId, Instant revokedBefore);

  /**
   * The revocation in force for the user, if any.
   *
   * @throws IllegalStateException when it cannot be read
   */
  Optional<SessionRevocation> find(UUID institutionId, UUID userId);
}
