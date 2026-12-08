package ec.edu.mentora.attendance.application.port.out;

import java.util.Set;
import java.util.UUID;

public interface ActorProvider {
  Actor currentActor();

  enum Role {
    REPRESENTATIVE,
    TEACHER
  }

  record Actor(UUID actorId, UUID tenantId, Set<Role> roles, Set<UUID> representedStudentIds) {
    public Actor {
      if (actorId == null || tenantId == null || roles == null || representedStudentIds == null) {
        throw new IllegalArgumentException("Authenticated actor context is incomplete");
      }
      roles = Set.copyOf(roles);
      representedStudentIds = Set.copyOf(representedStudentIds);
    }

    public boolean hasRole(Role role) {
      return roles.contains(role);
    }

    public boolean represents(UUID studentId) {
      return representedStudentIds.contains(studentId);
    }
  }
}
