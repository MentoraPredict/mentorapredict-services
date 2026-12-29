package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ContenidoRepository;
import ec.edu.mentora.content.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.TipoContenido;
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

/** Use cases that create, list, read and edit the working copy of contents. */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Service
public class ContenidoService {

  private static final String OPERACION_CREAR = "crear-contenido";

  private final ContenidoRepository contenidos;
  private final IdempotenciaRepository idempotencia;
  private final AccesoContenido acceso;
  private final ClockProvider reloj;
  private final IdGenerator ids;
  private final CacheContenidoAplicacion cache;

  public ContenidoService(
      ContenidoRepository contenidos,
      IdempotenciaRepository idempotencia,
      AccesoContenido acceso,
      ClockProvider reloj,
      IdGenerator ids,
      CacheContenidoAplicacion cache) {
    this.contenidos = contenidos;
    this.idempotencia = idempotencia;
    this.acceso = acceso;
    this.reloj = reloj;
    this.ids = ids;
    this.cache = cache;
  }

  /** Creates a draft content, or returns the one produced by an earlier request with the key. */
  @Transactional
  public ResultadoContenido crear(CrearContenidoCommand cmd, String clave, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          String claveValida = ClavesIdempotencia.validar(clave);
          UUID id = ids.newId();
          Optional<UUID> previa = idempotencia.reservar(claveValida, operacion(actor), id);
          if (previa.isPresent()) {
            return new ResultadoContenido(cargar(previa.get()), false);
          }
          acceso.exigirDocenteTitular(actor, cmd.aulaId());
          acceso.exigirUnidadPublicada(cmd.unidadId(), cmd.aulaId());
          if (cmd.tipo() == TipoContenido.ARCHIVO && cmd.archivoId() != null) {
            acceso.exigirArchivoNoBloqueado(cmd.archivoId());
          }
          Instant ahora = reloj.clock().instant();
          Contenido nuevo =
              Contenido.nuevo(
                  id,
                  actor.tenantId(),
                  cmd.aulaId(),
                  cmd.unidadId(),
                  cmd.titulo(),
                  cmd.descripcion(),
                  cmd.tipo(),
                  cmd.contenidoTexto(),
                  cmd.url(),
                  cmd.archivoId(),
                  actor.actorId(),
                  ahora);
          contenidos.crear(nuevo);
          return new ResultadoContenido(nuevo, true);
        });
  }

  /** Lists the contents visible to the actor after applying the optional filters. */
  @Transactional(readOnly = true)
  public List<Contenido> listar(
      @Nullable UUID aulaId,
      @Nullable UUID unidadId,
      @Nullable EstadoContenido estado,
      @Nullable TipoContenido tipo,
      Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          if (aulaId != null && usaCacheDeAula(aulaId, estado, actor)) {
            return filtrar(
                cache.publicadosDeAula(actor.tenantId(), aulaId), unidadId, estado, tipo, actor);
          }
          return contenidos.listar(aulaId, unidadId, estado, tipo).stream()
              .filter(contenido -> acceso.puedeLeer(actor, contenido))
              .toList();
        });
  }

  /** Loads one content or hides it with 404 when it is not visible to the actor. */
  @Transactional(readOnly = true)
  public Contenido obtener(UUID contenidoId, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          Contenido contenido = cargarConCache(contenidoId, actor.tenantId());
          acceso.exigirLectura(actor, contenido);
          return contenido;
        });
  }

  /** Edits the working copy when If-Match matches the current content version. */
  @Transactional
  public Contenido actualizar(
      UUID contenidoId, ActualizarContenidoCommand cmd, long versionEsperada, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          Contenido actual =
              contenidos
                  .buscarParaActualizar(contenidoId)
                  .orElseThrow(() -> noEncontrado(contenidoId));
          acceso.exigirPropietario(actor, actual);
          if (actual.version() != versionEsperada) {
            throw new VersionDesactualizadaException(versionEsperada, actual.version());
          }
          if (actual.tipo() == TipoContenido.ARCHIVO && cmd.archivoId() != null) {
            acceso.exigirArchivoNoBloqueado(cmd.archivoId());
          }
          Contenido candidato =
              actual.conCambios(
                  cmd.titulo(),
                  cmd.descripcion(),
                  cmd.contenidoTexto(),
                  cmd.url(),
                  cmd.archivoId(),
                  reloj.clock().instant());
          if (!contenidos.actualizar(candidato, versionEsperada)) {
            throw new VersionDesactualizadaException(versionEsperada, actual.version());
          }
          cache.invalidarAula(actor.tenantId(), actual.aulaId());
          return candidato;
        });
  }

  private boolean usaCacheDeAula(UUID aulaId, @Nullable EstadoContenido estado, Actor actor) {
    if (!cache.habilitado()) {
      return false;
    }
    return estado == EstadoContenido.PUBLICADO || !acceso.esPropietario(actor, aulaId);
  }

  private List<Contenido> filtrar(
      List<Contenido> publicados,
      @Nullable UUID unidadId,
      @Nullable EstadoContenido estado,
      @Nullable TipoContenido tipo,
      Actor actor) {
    return publicados.stream()
        .filter(contenido -> unidadId == null || unidadId.equals(contenido.unidadId()))
        .filter(contenido -> estado == null || contenido.estado() == estado)
        .filter(contenido -> tipo == null || contenido.tipo() == tipo)
        .filter(contenido -> acceso.puedeLeer(actor, contenido))
        .toList();
  }

  private Contenido cargarConCache(UUID contenidoId, UUID tenantId) {
    if (cache.habilitado()) {
      Optional<Contenido> publicado = cache.buscarPublicado(tenantId, contenidoId);
      if (publicado.isPresent()) {
        return publicado.get();
      }
    }
    Contenido contenido = cargar(contenidoId);
    if (contenido.estado() == EstadoContenido.PUBLICADO) {
      cache.calentarAula(tenantId, contenido.aulaId());
    }
    return contenido;
  }

  private Contenido cargar(UUID contenidoId) {
    return contenidos.buscar(contenidoId).orElseThrow(() -> noEncontrado(contenidoId));
  }

  /** Idempotency keys are scoped to the actor so two teachers never share a reservation. */
  private static String operacion(Actor actor) {
    return OPERACION_CREAR + ":" + actor.actorId();
  }

  private static NotFoundException noEncontrado(UUID contenidoId) {
    return new NotFoundException("CNT-404", "Content not found: " + contenidoId);
  }
}
