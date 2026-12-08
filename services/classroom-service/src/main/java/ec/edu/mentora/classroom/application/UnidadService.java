package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.application.port.in.PublicarUnidadCommand;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.CacheAulaPort;
import ec.edu.mentora.classroom.application.port.out.EventoOutboxPort;
import ec.edu.mentora.classroom.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.classroom.application.port.out.UnidadRepository;
import ec.edu.mentora.classroom.domain.Unidad;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases that publish and list the units of a classroom. */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Service
public class UnidadService {

  private static final String OPERACION = "publicar-unidad";

  private final AccesoAula acceso;
  private final UnidadRepository unidades;
  private final IdempotenciaRepository idempotencia;
  private final EventoOutboxPort outbox;
  private final EventosContenido eventos;
  private final CacheAulaPort cache;
  private final ClockProvider reloj;
  private final IdGenerator ids;

  public UnidadService(
      AccesoAula acceso,
      UnidadRepository unidades,
      IdempotenciaRepository idempotencia,
      EventoOutboxPort outbox,
      EventosContenido eventos,
      CacheAulaPort cache,
      ClockProvider reloj,
      IdGenerator ids) {
    this.acceso = acceso;
    this.unidades = unidades;
    this.idempotencia = idempotencia;
    this.outbox = outbox;
    this.eventos = eventos;
    this.cache = cache;
    this.reloj = reloj;
    this.ids = ids;
  }

  /** Publishes the unit, or returns the one produced by an earlier request with the same key. */
  @Transactional
  public ResultadoUnidad publicar(
      UUID aulaId, PublicarUnidadCommand comando, String clave, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          acceso.cargarParaEscritura(aulaId, actor);
          String claveValida = ClavesIdempotencia.validar(clave);
          UUID propuesto = ids.newId();
          Optional<UUID> previa = idempotencia.reservar(claveValida, OPERACION, propuesto);
          if (previa.isPresent()) {
            return new ResultadoUnidad(cargar(aulaId, previa.get()), false);
          }
          return new ResultadoUnidad(crear(aulaId, comando, propuesto, actor), true);
        });
  }

  @Transactional(readOnly = true)
  public List<Unidad> listar(UUID aulaId, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          acceso.cargarYExigirMiembro(aulaId, actor);
          return unidades.listar(aulaId);
        });
  }

  private Unidad crear(UUID aulaId, PublicarUnidadCommand comando, UUID id, Actor actor) {
    int orden = comando.orden() == null ? unidades.siguienteOrden(aulaId) : comando.orden();
    Instant ahora = reloj.clock().instant();
    Unidad unidad =
        new Unidad(
            id,
            aulaId,
            comando.titulo(),
            comando.descripcion(),
            orden,
            comando.iniciaEn(),
            comando.terminaEn(),
            ahora);
    unidades.save(unidad);
    outbox.guardar(eventos.unidadPublicada(actor.tenantId(), unidad));
    cache.invalidarAula(actor.tenantId(), aulaId);
    return unidad;
  }

  private Unidad cargar(UUID aulaId, UUID unidadId) {
    return unidades
        .find(aulaId, unidadId)
        .orElseThrow(
            () ->
                new ConflictException(
                    "AUL-IDEMPOTENCIA-AULA",
                    "The idempotency key was used for another classroom: " + unidadId));
  }
}
