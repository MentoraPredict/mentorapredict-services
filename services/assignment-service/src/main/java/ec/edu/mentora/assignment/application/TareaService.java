package ec.edu.mentora.assignment.application;

import ec.edu.mentora.assignment.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.assignment.application.port.out.EventoOutboxPort;
import ec.edu.mentora.assignment.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.assignment.application.port.out.TareaRepository;
import ec.edu.mentora.assignment.domain.CriterioRubrica;
import ec.edu.mentora.assignment.domain.EstadoTarea;
import ec.edu.mentora.assignment.domain.Rubrica;
import ec.edu.mentora.assignment.domain.Tarea;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases that create, list, read, edit and publish assignments. */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Service
public class TareaService {

  private static final String OPERACION_CREAR = "crear-tarea";
  private static final String OPERACION_PUBLICAR = "publicar-tarea";

  private final TareaRepository tareas;
  private final IdempotenciaRepository idempotencia;
  private final EventoOutboxPort outbox;
  private final EventosTarea eventos;
  private final AccesoAsignatura acceso;
  private final ClockProvider reloj;
  private final IdGenerator ids;

  public TareaService(
      TareaRepository tareas,
      IdempotenciaRepository idempotencia,
      EventoOutboxPort outbox,
      EventosTarea eventos,
      AccesoAsignatura acceso,
      ClockProvider reloj,
      IdGenerator ids) {
    this.tareas = tareas;
    this.idempotencia = idempotencia;
    this.outbox = outbox;
    this.eventos = eventos;
    this.acceso = acceso;
    this.reloj = reloj;
    this.ids = ids;
  }

  /**
   * Creates an assignment. By default it is published immediately and emits {@code TareaPublicada};
   * with {@code borrador} true it stays hidden from students until published.
   */
  @Transactional
  public ResultadoTarea crear(CrearTareaCommand cmd, @Nullable String clave, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          UUID id = ids.newId();
          Optional<ResultadoTarea> previa = repetir(clave, OPERACION_CREAR, actor, id);
          if (previa.isPresent()) {
            return previa.get();
          }
          acceso.exigirDocenteTitular(actor, cmd.aulaId());
          if (cmd.unidadId() != null) {
            acceso.exigirUnidadPublicada(cmd.unidadId(), cmd.aulaId());
          }
          Rubrica rubrica = construirRubrica(cmd.rubrica());
          Instant ahora = reloj.clock().instant();
          Tarea nueva =
              Tarea.nuevaBorrador(
                  id,
                  actor.tenantId(),
                  cmd.aulaId(),
                  cmd.unidadId(),
                  cmd.titulo(),
                  cmd.descripcion(),
                  cmd.puntajeMaximo(),
                  cmd.venceEn(),
                  cmd.permiteEntregaTardia(),
                  actor.actorId(),
                  rubrica,
                  ahora);
          Tarea resultante = cmd.borrador() ? nueva : publicarAhora(nueva, actor, ahora);
          tareas.crear(resultante);
          if (resultante.estado() == EstadoTarea.PUBLICADA) {
            outbox.guardar(eventos.tareaPublicada(actor.tenantId(), resultante));
          }
          return new ResultadoTarea(resultante, true);
        });
  }

  /** Lists the assignments visible to the actor after applying the optional filters. */
  @Transactional(readOnly = true)
  public List<Tarea> listar(
      UUID aulaId, @Nullable UUID unidadId, @Nullable EstadoTarea estado, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          if (estado == EstadoTarea.BORRADOR && !acceso.esPropietario(actor, aulaId)) {
            return List.of();
          }
          return tareas.listar(aulaId, unidadId, estado).stream()
              .filter(tarea -> acceso.puedeLeer(actor, tarea))
              .toList();
        });
  }

  /** Loads one assignment or hides it with 404 when it is not visible to the actor. */
  @Transactional(readOnly = true)
  public Tarea obtener(UUID tareaId, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          Tarea tarea = cargar(tareaId);
          acceso.exigirLectura(actor, tarea);
          return tarea;
        });
  }

  /** Edits an assignment when If-Match matches the current version. */
  @Transactional
  public Tarea actualizar(
      UUID tareaId, ActualizarTareaCommand cmd, long versionEsperada, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          Tarea actual = cargarParaActualizar(tareaId);
          acceso.exigirPropietario(actor, actual);
          if (actual.version() != versionEsperada) {
            throw new VersionDesactualizadaException(versionEsperada, actual.version());
          }
          boolean cambiaRubrica = cmd.rubrica() != null;
          if (cambiaRubrica && actual.estado() == EstadoTarea.PUBLICADA) {
            throw new ConflictException(
                "ASG-RUBRICA-PUBLICADA",
                "La rúbrica de una tarea publicada ya no puede modificarse");
          }
          Rubrica nuevaRubrica = cambiaRubrica ? construirRubrica(cmd.rubrica()) : null;
          Tarea candidata =
              actual.conCambios(
                  cmd.titulo(),
                  cmd.descripcion(),
                  cmd.puntajeMaximo(),
                  cmd.venceEn(),
                  cmd.permiteEntregaTardia(),
                  nuevaRubrica,
                  reloj.clock().instant());
          if (!tareas.actualizar(candidata, versionEsperada, cambiaRubrica)) {
            throw new VersionDesactualizadaException(versionEsperada, actual.version());
          }
          return candidata;
        });
  }

  /**
   * Publishes a draft assignment and emits {@code TareaPublicada} in the same transaction. Only the
   * owning titular teacher can publish, and the optional idempotency key makes retries safe.
   */
  @Transactional
  public ResultadoTarea publicar(
      UUID tareaId, long versionEsperada, @Nullable String clave, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          Optional<ResultadoTarea> previa = repetir(clave, OPERACION_PUBLICAR, actor, tareaId);
          if (previa.isPresent()) {
            return previa.get();
          }
          Tarea actual = cargarParaActualizar(tareaId);
          acceso.exigirPropietario(actor, actual);
          if (actual.version() != versionEsperada) {
            throw new VersionDesactualizadaException(versionEsperada, actual.version());
          }
          if (actual.estado() != EstadoTarea.BORRADOR) {
            throw new ConflictException(
                "ASG-TAREA-YA-PUBLICADA", "La tarea ya fue publicada anteriormente");
          }
          Instant ahora = reloj.clock().instant();
          Tarea publicada = actual.publicar(actor.actorId(), ahora, ahora);
          if (!tareas.actualizar(publicada, versionEsperada, false)) {
            throw new VersionDesactualizadaException(versionEsperada, actual.version());
          }
          outbox.guardar(eventos.tareaPublicada(actor.tenantId(), publicada));
          return new ResultadoTarea(publicada, true);
        });
  }

  private Tarea publicarAhora(Tarea borrador, Actor actor, Instant ahora) {
    return borrador.publicar(actor.actorId(), ahora, ahora);
  }

  /** Reserves the optional key and returns the original result when it was already used. */
  private Optional<ResultadoTarea> repetir(
      @Nullable String clave, String base, Actor actor, UUID recursoId) {
    if (clave == null) {
      return Optional.empty();
    }
    String claveValida = ClavesIdempotencia.validar(clave);
    return idempotencia
        .reservar(claveValida, operacion(base, actor), recursoId)
        .map(id -> new ResultadoTarea(cargar(id), false));
  }

  /** Builds a rubric from the command; an absent or empty list means no rubric. */
  private @Nullable Rubrica construirRubrica(@Nullable List<CriterioRubricaCommand> criterios) {
    if (criterios == null) {
      return null;
    }
    List<CriterioRubrica> dominio =
        criterios.stream()
            .map(
                criterio ->
                    new CriterioRubrica(ids.newId(), criterio.descripcion(), criterio.porcentaje()))
            .toList();
    return Rubrica.nueva(ids.newId(), dominio);
  }

  private Tarea cargar(UUID tareaId) {
    return tareas.buscar(tareaId).orElseThrow(() -> noEncontrada(tareaId));
  }

  private Tarea cargarParaActualizar(UUID tareaId) {
    return tareas.buscarParaActualizar(tareaId).orElseThrow(() -> noEncontrada(tareaId));
  }

  /** Idempotency keys are scoped to the actor so two teachers never share a reservation. */
  private static String operacion(String base, Actor actor) {
    return base + ":" + actor.actorId();
  }

  private static NotFoundException noEncontrada(UUID tareaId) {
    return new NotFoundException("ASG-TAREA-NO-ENCONTRADA", "No se encontró la tarea: " + tareaId);
  }
}
