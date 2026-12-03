package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.application.port.in.CrearAulaCommand;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.classroom.application.port.out.AulaRepository;
import ec.edu.mentora.classroom.application.port.out.EventoOutboxPort;
import ec.edu.mentora.classroom.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.classroom.application.port.out.MiembroAulaRepository;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.error.ValidationException;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases that create, read, list and close classrooms. */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Service
public class AulaService {

  private static final String OPERACION_CREAR = "crear-aula";
  private static final int LONGITUD_MAXIMA_CLAVE = 100;

  private final AulaRepository aulas;
  private final MiembroAulaRepository miembros;
  private final IdempotenciaRepository idempotencia;
  private final EventoOutboxPort outbox;
  private final EventosAula eventos;
  private final AutorizacionAula autorizacion;
  private final ClockProvider reloj;
  private final IdGenerator ids;

  public AulaService(
      AulaRepository aulas,
      MiembroAulaRepository miembros,
      IdempotenciaRepository idempotencia,
      EventoOutboxPort outbox,
      EventosAula eventos,
      AutorizacionAula autorizacion,
      ClockProvider reloj,
      IdGenerator ids) {
    this.aulas = aulas;
    this.miembros = miembros;
    this.idempotencia = idempotencia;
    this.outbox = outbox;
    this.eventos = eventos;
    this.autorizacion = autorizacion;
    this.reloj = reloj;
    this.ids = ids;
  }

  /** Creates the classroom or returns the one produced by an earlier request with the same key. */
  @Transactional
  public ResultadoAula crear(CrearAulaCommand comando, String clave, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          autorizacion.exigirRolCreador(actor);
          String claveValida = validarClave(clave);
          UUID docenteId = resolverDocente(comando.docenteId(), actor);
          Optional<Aula> existente =
              aulas.findByNaturalKey(
                  comando.anioLectivo(), comando.paraleloId(), comando.asignaturaId());
          autorizacion.exigirCreador(actor, existente.map(Aula::docenteId).orElse(docenteId));
          UUID propuesto = existente.map(Aula::id).orElseGet(ids::newId);
          Optional<UUID> previa = idempotencia.reservar(claveValida, OPERACION_CREAR, propuesto);
          if (previa.isPresent()) {
            return new ResultadoAula(cargar(previa.get()), false);
          }
          if (existente.isPresent()) {
            return new ResultadoAula(existente.get(), false);
          }
          return new ResultadoAula(crearNueva(comando, propuesto, docenteId, actor), true);
        });
  }

  @Transactional(readOnly = true)
  public Aula obtener(UUID aulaId, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          Aula aula = cargar(aulaId);
          exigirLectura(actor, aula);
          return aula;
        });
  }

  @Transactional(readOnly = true)
  public List<Aula> listar(@Nullable Integer anioLectivo, Actor actor) {
    if (!actor.esAdministrador() && !actor.tiene(Rol.DOCENTE)) {
      throw new AccessDeniedException("Only a teacher or an administrator can list classrooms");
    }
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> aulas.listar(anioLectivo, actor.esAdministrador() ? null : actor.actorId()));
  }

  /** Closes the classroom. A second close returns the same row and emits no second event. */
  @Transactional
  public Aula cerrar(UUID aulaId, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          Aula aula = cargarParaEscritura(aulaId);
          autorizacion.exigirGestor(actor, aula);
          Instant ahora = reloj.clock().instant();
          boolean cambio = aulas.cerrar(aulaId, ahora);
          Aula cerrada = cargar(aulaId);
          if (cambio) {
            outbox.guardar(eventos.aulaCerrada(actor.tenantId(), cerrada));
          }
          return cerrada;
        });
  }

  private Aula crearNueva(CrearAulaCommand comando, UUID id, UUID docenteId, Actor actor) {
    Instant ahora = reloj.clock().instant();
    Aula aula =
        new Aula(
            id,
            comando.anioLectivo(),
            comando.paraleloId(),
            comando.asignaturaId(),
            docenteId,
            comando.nombre(),
            comando.codigo(),
            EstadoAula.ACTIVA,
            ahora,
            ahora);
    aulas.save(aula);
    outbox.guardar(eventos.aulaCreada(actor.tenantId(), aula));
    return aula;
  }

  private UUID resolverDocente(@Nullable UUID solicitado, Actor actor) {
    if (solicitado != null) {
      return solicitado;
    }
    if (actor.tiene(Rol.DOCENTE)) {
      return actor.actorId();
    }
    throw new ValidationException(
        "AUL-DOCENTE-REQUERIDO", "An administrator must choose the titular teacher");
  }

  private Aula cargar(UUID aulaId) {
    return aulas
        .findById(aulaId)
        .orElseThrow(() -> new NotFoundException("AUL-404", "Classroom not found: " + aulaId));
  }

  private Aula cargarParaEscritura(UUID aulaId) {
    return aulas
        .findByIdForUpdate(aulaId)
        .orElseThrow(() -> new NotFoundException("AUL-404", "Classroom not found: " + aulaId));
  }

  private void exigirLectura(Actor actor, Aula aula) {
    boolean vinculado =
        miembros.esMiembroActivo(aula.id(), actor.actorId())
            || miembros.esRepresentanteDeMiembro(aula.id(), actor.actorId());
    autorizacion.exigirLectura(actor, aula, vinculado);
  }

  private static String validarClave(String clave) {
    String limpia = clave == null ? "" : clave.trim();
    if (limpia.isEmpty() || limpia.length() > LONGITUD_MAXIMA_CLAVE) {
      throw new ValidationException(
          "AUL-IDEMPOTENCIA",
          "The Idempotency-Key must have between 1 and " + LONGITUD_MAXIMA_CLAVE + " characters");
    }
    return limpia;
  }
}
