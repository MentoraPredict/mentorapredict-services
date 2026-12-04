package ec.edu.mentora.idn.domain.session;

import java.util.Objects;
import java.util.UUID;

/** The revocation in force for one user. */
public record UserRevocation(UUID userId, SessionRevocation revocation) {

  public UserRevocation {
    Objects.requireNonNull(userId, "userId");
    Objects.requireNonNull(revocation, "revocation");
  }
}
