package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
import ec.edu.mentora.attendance.application.port.out.RelacionAcademicaPort;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Object-level rules of the attendance API.
 *
 * <p>A role alone never grants access: the actor must also have the academic relationship that the
 * operation needs. Missing data denies the request (fail closed). Inspectors, authorities and
 * administrators have a read-only institutional permission; they never decide a justification.
 */
@Component
public class AutorizacionAsistencia {

  private final RelacionAcademicaPort relaciones;

  public AutorizacionAsistencia(RelacionAcademicaPort relaciones) {
    this.relaciones = relaciones;
  }

  /** Only the teacher assigned to the classroom can open, close or record attendance. */
  public void exigirDocenteDeAula(Actor actor, UUID aulaId) {
    if (!actor.hasRole(Role.TEACHER) || !relaciones.docenteAsignado(aulaId, actor.actorId())) {
      throw new SecurityException("Only the teacher assigned to the classroom can do this");
    }
  }

  public void exigirRegistroDeAsistencia(Actor actor, UUID aulaId, UUID estudianteId) {
    exigirDocenteDeAula(actor, aulaId);
    if (!relaciones.estudianteMatriculado(aulaId, estudianteId)) {
      throw new SecurityException("The student is not enrolled in the classroom");
    }
  }

  /** A session can be read by its teacher, its students, their representatives or an inspector. */
  public void exigirLecturaDeAula(Actor actor, UUID aulaId) {
    if (tieneLecturaInstitucional(actor)) {
      return;
    }
    if (actor.hasRole(Role.TEACHER)) {
      exigirDocenteDeAula(actor, aulaId);
      return;
    }
    if (actor.hasRole(Role.STUDENT) && relaciones.estudianteMatriculado(aulaId, actor.actorId())) {
      return;
    }
    if (actor.hasRole(Role.REPRESENTATIVE)
        && relaciones.representanteTieneEstudianteEnAula(actor.actorId(), aulaId)) {
      return;
    }
    throw new SecurityException("The actor has no relationship with this classroom");
  }

  /** A student's attendance is visible to the student, a linked representative or an inspector. */
  public void exigirLecturaDeEstudiante(Actor actor, UUID estudianteId) {
    if (tieneLecturaInstitucional(actor)) {
      return;
    }
    if (actor.hasRole(Role.STUDENT) && actor.actorId().equals(estudianteId)) {
      return;
    }
    if (actor.hasRole(Role.REPRESENTATIVE)
        && relaciones.representanteVinculado(actor.actorId(), estudianteId)) {
      return;
    }
    throw new SecurityException("The actor cannot read this student's attendance");
  }

  /**
   * A justification is visible to its teacher, its student, a linked representative or an
   * inspector.
   */
  public void exigirLecturaDeJustificacion(Actor actor, UUID aulaId, UUID estudianteId) {
    if (tieneLecturaInstitucional(actor)) {
      return;
    }
    if (actor.hasRole(Role.TEACHER) && relaciones.docenteAsignado(aulaId, actor.actorId())) {
      return;
    }
    if (actor.hasRole(Role.STUDENT) && actor.actorId().equals(estudianteId)) {
      return;
    }
    if (actor.hasRole(Role.REPRESENTATIVE)
        && relaciones.representanteVinculado(actor.actorId(), estudianteId)) {
      return;
    }
    throw new SecurityException("The actor cannot read this justification");
  }

  /** Decisions belong to the teacher of the classroom, an inspector or a tutor. */
  public void exigirDecision(Actor actor, UUID aulaId) {
    if (actor.hasAnyRole(Role.INSPECTOR, Role.COUNSELOR)) {
      return;
    }
    exigirDocenteDeAula(actor, aulaId);
  }

  /** Only administrators and inspectors read the absence rules. */
  public void exigirLecturaDeReglas(Actor actor) {
    if (!actor.hasAnyRole(Role.ADMINISTRATOR, Role.INSPECTOR)) {
      throw new SecurityException("The actor cannot read the absence rules");
    }
  }

  /** Only an administrator changes the absence rules. */
  public void exigirActualizacionDeReglas(Actor actor) {
    if (!actor.hasRole(Role.ADMINISTRATOR)) {
      throw new SecurityException("Only an administrator can change the absence rules");
    }
  }

  public void exigirRepresentanteDe(Actor actor, UUID estudianteId) {
    if (!actor.hasRole(Role.REPRESENTATIVE)
        || !relaciones.representanteVinculado(actor.actorId(), estudianteId)) {
      throw new SecurityException("The student is not represented by this user");
    }
  }

  /** Drops the records that the actor cannot see; the session itself was already authorized. */
  public List<RegistroAsistencia> visibles(Actor actor, List<RegistroAsistencia> registros) {
    if (tieneLecturaInstitucional(actor) || actor.hasRole(Role.TEACHER)) {
      return List.copyOf(registros);
    }
    if (actor.hasRole(Role.STUDENT)) {
      return filtrar(registros, estudiante -> estudiante.equals(actor.actorId()));
    }
    if (actor.hasRole(Role.REPRESENTATIVE)) {
      var vinculados = relaciones.estudiantesRepresentados(actor.actorId());
      return filtrar(registros, vinculados::contains);
    }
    throw new SecurityException("The actor cannot list attendance");
  }

  public boolean tieneLecturaInstitucional(Actor actor) {
    return actor.hasAnyRole(Role.ADMINISTRATOR, Role.AUTHORITY, Role.INSPECTOR, Role.COUNSELOR);
  }

  private static List<RegistroAsistencia> filtrar(
      List<RegistroAsistencia> registros, java.util.function.Predicate<UUID> permitido) {
    List<RegistroAsistencia> visibles = new ArrayList<>();
    for (RegistroAsistencia registro : registros) {
      if (permitido.test(registro.estudianteId())) {
        visibles.add(registro);
      }
    }
    return List.copyOf(visibles);
  }
}
