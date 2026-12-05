package ec.edu.mentora.idn.application.session;

import java.util.Set;
import java.util.UUID;

/** A user who may hold a session with a password alone, and their roles. */
record SessionRoles(UUID userId, Set<String> roles) {
  SessionRoles {
    roles = Set.copyOf(roles);
  }
}
