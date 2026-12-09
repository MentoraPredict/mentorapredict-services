package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.AulaRepository;
import ec.edu.mentora.classroom.application.port.out.MiembroAulaRepository;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Loads a classroom and applies the access rules of the content use cases.
 *
 * <p>Keeping the rules here means units, announcements, calendar and activity all answer the same
 * way to a missing classroom, a closed classroom or an actor that is not a member.
 */
@Component
public class AccesoAula {

  static final String AULA_CERRADA = "AUL-AULA-CERRADA";

  private final AulaRepository aulas;
  private final MiembroAulaRepository miembros;
  private final AutorizacionAula autorizacion;

  public AccesoAula(
      AulaRepository aulas, MiembroAulaRepository miembros, AutorizacionAula autorizacion) {
    this.aulas = aulas;
    this.miembros = miembros;
    this.autorizacion = autorizacion;
  }

  /** Loads the classroom or fails with 404. */
  public Aula cargar(UUID aulaId) {
    return aulas
        .findById(aulaId)
        .orElseThrow(() -> new NotFoundException("AUL-404", "Classroom not found: " + aulaId));
  }

  /** Loads the classroom for a write of the titular teacher or an administrator. */
  public Aula cargarParaEscritura(UUID aulaId, Actor actor) {
    Aula aula =
        aulas
            .findByIdForUpdate(aulaId)
            .orElseThrow(() -> new NotFoundException("AUL-404", "Classroom not found: " + aulaId));
    autorizacion.exigirGestor(actor, aula);
    if (aula.estaCerrada()) {
      throw new ConflictException(
          AULA_CERRADA, "A closed classroom rejects content changes: " + aulaId);
    }
    return aula;
  }

  /** Loads the classroom and requires the actor to be a member, its teacher or an administrator. */
  public Aula cargarYExigirMiembro(UUID aulaId, Actor actor) {
    Aula aula = cargar(aulaId);
    boolean miembro = miembros.esMiembroActivo(aulaId, actor.actorId());
    autorizacion.exigirMiembro(actor, aula, miembro);
    return aula;
  }

  /**
   * Loads the classroom and requires the actor to be linked to it, directly or as representative.
   */
  public Aula cargarYExigirLectura(UUID aulaId, Actor actor) {
    Aula aula = cargar(aulaId);
    boolean vinculado =
        miembros.esMiembroActivo(aulaId, actor.actorId())
            || miembros.esRepresentanteDeMiembro(aulaId, actor.actorId());
    autorizacion.exigirLectura(actor, aula, vinculado);
    return aula;
  }

  /** Loads the classroom and requires the activity read rule. */
  public Aula cargarYExigirLecturaActividad(UUID aulaId, Actor actor) {
    Aula aula = cargar(aulaId);
    autorizacion.exigirLecturaActividad(actor, aula);
    return aula;
  }

  /** Loads the classroom and requires the activity write rule. */
  public Aula cargarYExigirEscrituraActividad(UUID aulaId, Actor actor) {
    Aula aula = cargar(aulaId);
    boolean miembro = miembros.esMiembroActivo(aulaId, actor.actorId());
    autorizacion.exigirEscrituraActividad(actor, aula, miembro);
    return aula;
  }
}
