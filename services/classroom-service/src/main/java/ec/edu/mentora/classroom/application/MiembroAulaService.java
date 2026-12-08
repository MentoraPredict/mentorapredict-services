package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.AulaRepository;
import ec.edu.mentora.classroom.application.port.out.EventoOutboxPort;
import ec.edu.mentora.classroom.application.port.out.MiembroAulaRepository;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoMiembro;
import ec.edu.mentora.classroom.domain.MiembroAula;
import ec.edu.mentora.classroom.domain.RolMiembro;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases that enroll, withdraw and list the members of a classroom. */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Service
public class MiembroAulaService {

  private static final String AULA_CERRADA = "AUL-AULA-CERRADA";

  private final AulaRepository aulas;
  private final MiembroAulaRepository miembros;
  private final EventoOutboxPort outbox;
  private final EventosAula eventos;
  private final AutorizacionAula autorizacion;
  private final ClockProvider reloj;

  public MiembroAulaService(
      AulaRepository aulas,
      MiembroAulaRepository miembros,
      EventoOutboxPort outbox,
      EventosAula eventos,
      AutorizacionAula autorizacion,
      ClockProvider reloj) {
    this.aulas = aulas;
    this.miembros = miembros;
    this.outbox = outbox;
    this.eventos = eventos;
    this.autorizacion = autorizacion;
    this.reloj = reloj;
  }

  /** Enrolls the student, or returns the active membership that already existed. */
  @Transactional
  public ResultadoMiembro matricular(
      UUID aulaId, UUID estudianteId, @Nullable String nombreVisible, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          cargarParaEscritura(aulaId, actor);
          Instant ahora = reloj.clock().instant();
          MiembroAula propuesto =
              new MiembroAula(
                  aulaId,
                  estudianteId,
                  RolMiembro.ESTUDIANTE,
                  EstadoMiembro.ACTIVO,
                  nombreVisible,
                  ahora,
                  null);
          boolean cambio = miembros.matricular(propuesto);
          MiembroAula miembro = cargarMiembro(aulaId, estudianteId);
          if (cambio) {
            outbox.guardar(
                eventos.estudianteMatriculado(actor.tenantId(), aulaId, estudianteId, ahora));
          }
          return new ResultadoMiembro(miembro, cambio);
        });
  }

  /** Withdraws the student. A second withdrawal returns the same row and emits no second event. */
  @Transactional
  public MiembroAula retirar(UUID aulaId, UUID estudianteId, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          cargarParaEscritura(aulaId, actor);
          Instant ahora = reloj.clock().instant();
          boolean cambio = miembros.retirar(aulaId, estudianteId, ahora);
          MiembroAula miembro = cargarMiembro(aulaId, estudianteId);
          if (cambio) {
            outbox.guardar(
                eventos.estudianteRetirado(actor.tenantId(), aulaId, estudianteId, ahora));
          }
          return miembro;
        });
  }

  @Transactional(readOnly = true)
  public List<MiembroAula> listar(UUID aulaId, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          Aula aula = cargar(aulaId);
          boolean vinculado =
              miembros.esMiembroActivo(aulaId, actor.actorId())
                  || miembros.esRepresentanteDeMiembro(aulaId, actor.actorId());
          autorizacion.exigirLectura(actor, aula, vinculado);
          return miembros.listarActivos(aulaId);
        });
  }

  private Aula cargarParaEscritura(UUID aulaId, Actor actor) {
    Aula aula =
        aulas
            .findByIdForUpdate(aulaId)
            .orElseThrow(() -> new NotFoundException("AUL-404", "Classroom not found: " + aulaId));
    autorizacion.exigirGestor(actor, aula);
    if (aula.estaCerrada()) {
      throw new ConflictException(
          AULA_CERRADA, "A closed classroom rejects membership changes: " + aulaId);
    }
    return aula;
  }

  private Aula cargar(UUID aulaId) {
    return aulas
        .findById(aulaId)
        .orElseThrow(() -> new NotFoundException("AUL-404", "Classroom not found: " + aulaId));
  }

  private MiembroAula cargarMiembro(UUID aulaId, UUID estudianteId) {
    return miembros
        .find(aulaId, estudianteId)
        .orElseThrow(
            () ->
                new NotFoundException(
                    "AUL-MIEMBRO-404",
                    "The student is not a member of the classroom: " + estudianteId));
  }
}
