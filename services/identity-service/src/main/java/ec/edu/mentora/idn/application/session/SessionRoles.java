package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.domain.session.SessionSource;
import java.util.Set;
import java.util.UUID;

/** A user who may hold a session opened that way, and their roles. */
record SessionRoles(UUID userId, Set<String> roles, SessionSource source) {
  SessionRoles {
    roles = Set.copyOf(roles);
  }
}
