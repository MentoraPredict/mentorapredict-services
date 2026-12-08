package ec.edu.mentora.classroom.application.port.out;

import java.util.Set;
import java.util.UUID;

/** The authenticated actor and the institution and roles of its Module A token. */
public interface ActorProvider {

  Actor actual();

  enum Rol {
    ADMINISTRADOR,
    DOCENTE,
    ESTUDIANTE,
    REPRESENTANTE
  }

  record Actor(UUID actorId, UUID tenantId, Set<Rol> roles) {
    public Actor {
      if (actorId == null || tenantId == null || roles == null) {
        throw new IllegalArgumentException("Authenticated actor context is incomplete");
      }
      roles = Set.copyOf(roles);
    }

    public boolean tiene(Rol rol) {
      return roles.contains(rol);
    }

    public boolean esAdministrador() {
      return tiene(Rol.ADMINISTRADOR);
    }
  }
}
