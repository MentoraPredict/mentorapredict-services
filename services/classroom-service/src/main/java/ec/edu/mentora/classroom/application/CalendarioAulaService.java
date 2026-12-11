package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.application.port.in.CrearActividadCalendarioCommand;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.AulaRepository;
import ec.edu.mentora.classroom.application.port.out.CacheAulaPort;
import ec.edu.mentora.classroom.application.port.out.CalendarioRepository;
import ec.edu.mentora.classroom.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.classroom.domain.ActividadCalendario;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases that create and read the calendar of the classrooms. */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Service
public class CalendarioAulaService {

  private static final String OPERACION = "crear-actividad-calendario";

  private final AccesoAula acceso;
  private final AulaRepository aulas;
  private final CalendarioRepository calendario;
  private final IdempotenciaRepository idempotencia;
  private final CacheAulaPort cache;
  private final ClockProvider reloj;
  private final IdGenerator ids;

  public CalendarioAulaService(
      AccesoAula acceso,
      AulaRepository aulas,
      CalendarioRepository calendario,
      IdempotenciaRepository idempotencia,
      CacheAulaPort cache,
      ClockProvider reloj,
      IdGenerator ids) {
    this.acceso = acceso;
    this.aulas = aulas;
    this.calendario = calendario;
    this.idempotencia = idempotencia;
    this.cache = cache;
    this.reloj = reloj;
    this.ids = ids;
  }

  /** Creates the calendar entry, or returns the one of an earlier request with the same key. */
  @Transactional
  public ResultadoCalendario crear(
      UUID aulaId, CrearActividadCalendarioCommand comando, String clave, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          acceso.cargarParaEscritura(aulaId, actor);
          String claveValida = ClavesIdempotencia.validar(clave);
          UUID propuesto = ids.newId();
          Optional<UUID> previa = idempotencia.reservar(claveValida, OPERACION, propuesto);
          if (previa.isPresent()) {
            return new ResultadoCalendario(cargar(aulaId, previa.get()), false);
          }
          return new ResultadoCalendario(crear(aulaId, comando, propuesto, actor), true);
        });
  }

  @Transactional(readOnly = true)
  public List<ActividadCalendario> listarDeAula(
      UUID aulaId, @Nullable Instant desde, @Nullable Instant hasta, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          acceso.cargarYExigirLectura(aulaId, actor);
          return calendario.listarPorAula(aulaId, desde, hasta);
        });
  }

  /** Calendar of every classroom the actor can see, which is what the agenda screen shows. */
  @Transactional(readOnly = true)
  public List<ActividadCalendario> listarDelActor(
      @Nullable Instant desde, @Nullable Instant hasta, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          List<UUID> visibles = aulas.listarIdsVisibles(actor.actorId(), actor.esAdministrador());
          return visibles.isEmpty() ? List.of() : calendario.listarPorAulas(visibles, desde, hasta);
        });
  }

  private ActividadCalendario crear(
      UUID aulaId, CrearActividadCalendarioCommand comando, UUID id, Actor actor) {
    Instant ahora = reloj.clock().instant();
    ActividadCalendario actividad =
        new ActividadCalendario(
            id,
            aulaId,
            comando.titulo(),
            comando.descripcion(),
            comando.tipo(),
            comando.inicioEn(),
            comando.finEn(),
            comando.todoElDia(),
            actor.actorId(),
            ahora);
    calendario.save(actividad);
    cache.invalidarAula(actor.tenantId(), aulaId);
    return actividad;
  }

  private ActividadCalendario cargar(UUID aulaId, UUID actividadId) {
    return calendario
        .find(aulaId, actividadId)
        .orElseThrow(
            () ->
                new ConflictException(
                    "AUL-IDEMPOTENCIA-AULA",
                    "The idempotency key was used for another classroom: " + actividadId));
  }
}
