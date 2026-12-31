package ec.edu.mentora.assignment.application;

import ec.edu.mentora.assignment.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.assignment.application.port.out.ProyeccionRepository;
import ec.edu.mentora.assignment.domain.AulaProyectada;
import ec.edu.mentora.assignment.domain.Tarea;
import ec.edu.mentora.assignment.domain.UnidadProyectada;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.error.ValidationException;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Authorization and visibility rules of ASG.
 *
 * <p>Only the owning classroom teacher (resolved through the AUL projections) can create, edit or
 * publish assignments. Any other actor, including students and representatives, only sees PUBLICADA
 * assignments; a draft answers 404 so its existence does not leak.
 */
@Component
public class AccesoAsignatura {

  private final ProyeccionRepository proyecciones;

  public AccesoAsignatura(ProyeccionRepository proyecciones) {
    this.proyecciones = proyecciones;
  }

  /** Checks that the unit is projected, published and belongs to the requested classroom. */
  public UnidadProyectada exigirUnidadPublicada(UUID unidadId, UUID aulaId) {
    UnidadProyectada unidad =
        proyecciones
            .buscarUnidad(unidadId)
            .orElseThrow(
                () ->
                    new ValidationException(
                        "ASG-UNIDAD-NO-DISPONIBLE",
                        "La unidad no está publicada o no existe: " + unidadId));
    if (!unidad.aulaId().equals(aulaId)) {
      throw new ValidationException("ASG-UNIDAD-AULA", "La unidad no pertenece al aula solicitada");
    }
    return unidad;
  }

  /** Requires an authenticated DOCENTE that the classroom projection identifies as titular. */
  public AulaProyectada exigirDocenteTitular(Actor actor, UUID aulaId) {
    if (!actor.esDocente()) {
      throw new AccessDeniedException("Solo el docente del aula puede administrar sus tareas");
    }
    AulaProyectada aula =
        proyecciones
            .buscarAula(aulaId)
            .orElseThrow(
                () ->
                    new NotFoundException(
                        "ASG-AULA-NO-ENCONTRADA", "No se encontró el aula: " + aulaId));
    if (!aula.esTitular(actor.actorId())) {
      throw new AccessDeniedException(
          "Solo el docente titular del aula " + aulaId + " puede administrar sus tareas");
    }
    if (aula.estaCerrada()) {
      throw new ConflictException(
          "ASG-AULA-CERRADA", "El aula cerrada no admite cambios: " + aulaId);
    }
    return aula;
  }

  /** Requires the actor to be the titular teacher of the classroom of an existing assignment. */
  public void exigirPropietario(Actor actor, Tarea tarea) {
    exigirDocenteTitular(actor, tarea.aulaId());
  }

  /** True when the actor is the titular teacher of the classroom. */
  public boolean esPropietario(Actor actor, UUID aulaId) {
    if (!actor.esDocente()) {
      return false;
    }
    return proyecciones
        .buscarAula(aulaId)
        .map(aula -> aula.esTitular(actor.actorId()))
        .orElse(false);
  }

  /** True when the actor can read the assignment in its current state. */
  public boolean puedeLeer(Actor actor, Tarea tarea) {
    if (esPropietario(actor, tarea.aulaId())) {
      return true;
    }
    return tarea.visibleParaNoGestor();
  }

  /** Loads the assignment for reading or fails with 404 when it is hidden from the actor. */
  public void exigirLectura(Actor actor, Tarea tarea) {
    if (!puedeLeer(actor, tarea)) {
      throw new NotFoundException(
          "ASG-TAREA-NO-ENCONTRADA", "No se encontró la tarea: " + tarea.id());
    }
  }
}
