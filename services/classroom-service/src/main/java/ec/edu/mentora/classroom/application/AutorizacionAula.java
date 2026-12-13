package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.classroom.domain.Aula;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Role rules of the classroom API.
 *
 * <p>Only the titular teacher or an administrator of the institution creates and closes a classroom
 * and changes its members. A closed classroom keeps allowing reads.
 */
@Component
public class AutorizacionAula {

  /** Rejects an actor that can never create a classroom, before the teacher is resolved. */
  public void exigirRolCreador(Actor actor) {
    if (!actor.esAdministrador() && !actor.tiene(Rol.DOCENTE)) {
      throw new AccessDeniedException("Only the titular teacher or an administrator can create it");
    }
  }

  public void exigirCreador(Actor actor, UUID docenteId) {
    if (actor.esAdministrador()) {
      return;
    }
    if (actor.tiene(Rol.DOCENTE) && actor.actorId().equals(docenteId)) {
      return;
    }
    throw new AccessDeniedException("Only the titular teacher or an administrator can create it");
  }

  public void exigirGestor(Actor actor, Aula aula) {
    if (actor.esAdministrador()) {
      return;
    }
    if (actor.tiene(Rol.DOCENTE) && actor.actorId().equals(aula.docenteId())) {
      return;
    }
    throw new AccessDeniedException("Only the titular teacher or an administrator can change it");
  }

  public void exigirLectura(Actor actor, Aula aula, boolean vinculado) {
    if (actor.esAdministrador() || actor.actorId().equals(aula.docenteId()) || vinculado) {
      return;
    }
    throw new AccessDeniedException("The actor is not allowed to read this classroom");
  }

  /** Reads reserved to the classroom itself: members, the titular teacher and administrators. */
  public void exigirMiembro(Actor actor, Aula aula, boolean miembro) {
    if (actor.esAdministrador() || actor.actorId().equals(aula.docenteId()) || miembro) {
      return;
    }
    throw new AccessDeniedException("Only a member of the classroom can read this resource");
  }

  /** The hourly activity is only readable by the titular teacher and administrators. */
  public void exigirLecturaActividad(Actor actor, Aula aula) {
    if (actor.esAdministrador() || actor.actorId().equals(aula.docenteId())) {
      return;
    }
    throw new AccessDeniedException(
        "Only the titular teacher or an administrator can read classroom activity");
  }

  /** Activity can be registered by any member, the titular teacher or an administrator. */
  public void exigirEscrituraActividad(Actor actor, Aula aula, boolean miembro) {
    if (actor.esAdministrador() || actor.actorId().equals(aula.docenteId()) || miembro) {
      return;
    }
    throw new AccessDeniedException("Only a member of the classroom can register activity");
  }
}
