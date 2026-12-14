package ec.edu.mentora.attendance.application.port.out;

import java.util.Set;
import java.util.UUID;

public interface ActorProvider {
  Actor currentActor();

  enum Role {
    ADMINISTRATOR,
    AUTHORITY,
    SECRETARY,
    INSPECTOR,
    TEACHER,
    STUDENT,
    REPRESENTATIVE,
    COUNSELOR,
    FINANCE,
    COORDINATOR
  }

  record Actor(UUID actorId, UUID tenantId, Set<Role> roles) {
    public Actor {
      if (actorId == null || tenantId == null || roles == null) {
        throw new IllegalArgumentException("Authenticated actor context is incomplete");
      }
      roles = Set.copyOf(roles);
    }

    public boolean hasRole(Role role) {
      return roles.contains(role);
    }

    public boolean hasAnyRole(Role... expected) {
      for (Role role : expected) {
        if (roles.contains(role)) {
          return true;
        }
      }
      return false;
    }
  }
}
