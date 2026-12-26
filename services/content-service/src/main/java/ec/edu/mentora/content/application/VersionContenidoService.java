package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ContenidoRepository;
import ec.edu.mentora.content.application.port.out.EventoOutboxPort;
import ec.edu.mentora.content.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.content.application.port.out.VersionContenidoRepository;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.content.domain.VersionContenido;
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

/** Use cases that list the immutable versions and publish a new one. */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Service
public class VersionContenidoService {

  private static final String OPERACION_PUBLICAR = "publicar-version";

  private final ContenidoRepository contenidos;
  private final VersionContenidoRepository versiones;
  private final IdempotenciaRepository idempotencia;
  private final EventoOutboxPort outbox;
  private final EventosContenido eventos;
  private final AccesoContenido acceso;
  private final ClockProvider reloj;
  private final IdGenerator ids;

  public VersionContenidoService(
      ContenidoRepository contenidos,
      VersionContenidoRepository versiones,
      IdempotenciaRepository idempotencia,
      EventoOutboxPort outbox,
      EventosContenido eventos,
      AccesoContenido acceso,
      ClockProvider reloj,
      IdGenerator ids) {
    this.contenidos = contenidos;
    this.versiones = versiones;
    this.idempotencia = idempotencia;
    this.outbox = outbox;
    this.eventos = eventos;
    this.acceso = acceso;
    this.reloj = reloj;
    this.ids = ids;
  }

  /** Lists the version history oldest to newest for an actor allowed to read the content. */
  @Transactional(readOnly = true)
  public List<VersionContenido> listar(UUID contenidoId, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          Contenido contenido = cargar(contenidoId);
          acceso.exigirLectura(actor, contenido);
          return versiones.listar(contenidoId);
        });
  }

  /**
   * Publishes the next immutable version. Previous versions are never modified. A file content
   * whose file is not released by the antivirus is rejected with ARCHIVO_EN_CUARENTENA; a stale
   * If-Match is rejected with VERSION_DESACTUALIZADA.
   */
  @Transactional
  public ResultadoVersion publicar(
      UUID contenidoId,
      @Nullable PublicarVersionCommand cmd,
      String clave,
      long versionEsperada,
      Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(), () -> publicarEnTenant(contenidoId, cmd, clave, versionEsperada, actor));
  }

  private ResultadoVersion publicarEnTenant(
      UUID contenidoId,
      @Nullable PublicarVersionCommand cmd,
      String clave,
      long versionEsperada,
      Actor actor) {
    Contenido actual =
        contenidos.buscarParaActualizar(contenidoId).orElseThrow(() -> noEncontrado(contenidoId));
    acceso.exigirPropietario(actor, actual);
    String claveValida = ClavesIdempotencia.validar(clave);
    UUID versionId = ids.newId();
    Optional<UUID> previa =
        idempotencia.reservar(claveValida, operacion(actor, contenidoId), versionId);
    if (previa.isPresent()) {
      return new ResultadoVersion(recuperarVersion(previa.get()), false);
    }
    if (actual.version() != versionEsperada) {
      throw new VersionDesactualizadaException(versionEsperada, actual.version());
    }
    return publicarNuevaVersion(actual, cmd, versionId, actor);
  }

  private ResultadoVersion publicarNuevaVersion(
      Contenido actual, @Nullable PublicarVersionCommand cmd, UUID versionId, Actor actor) {
    Instant ahora = reloj.clock().instant();
    Contenido candidato = aplicarOverrides(actual, cmd, ahora);
    if (candidato.tipo() == TipoContenido.ARCHIVO) {
      acceso.exigirArchivoLiberado(candidato.archivoId());
    }
    Contenido enRevision = candidato.enviarARevision(ahora);
    int numero = versiones.siguienteNumero(actual.id());
    if (numero != actual.ultimaVersion() + 1) {
      throw new ConflictException(
          "CNT-VERSION-CONFLICTO", "The version history is not consistent with the content");
    }
    Contenido publicado = enRevision.publicar(numero, ahora);
    VersionContenido version =
        VersionContenido.desde(versionId, publicado, numero, actor.actorId(), ahora);
    if (!contenidos.actualizar(publicado, actual.version())) {
      throw new VersionDesactualizadaException(actual.version(), actual.version());
    }
    versiones.guardar(version);
    outbox.guardar(
        actual.ultimaVersion() == 0
            ? eventos.contenidoPublicado(actor.tenantId(), publicado, version)
            : eventos.contenidoVersionado(actor.tenantId(), publicado, version));
    return new ResultadoVersion(version, true);
  }

  private VersionContenido recuperarVersion(UUID versionId) {
    return versiones
        .buscarPorId(versionId)
        .orElseThrow(
            () ->
                new ConflictException(
                    "CNT-IDEMPOTENCIA", "The idempotency key points to a missing content version"));
  }

  private static Contenido aplicarOverrides(
      Contenido actual, @Nullable PublicarVersionCommand cmd, Instant ahora) {
    if (cmd == null) {
      return actual.conCambios(null, null, null, null, null, ahora);
    }
    return actual.conCambios(null, null, cmd.contenidoTexto(), cmd.url(), cmd.archivoId(), ahora);
  }

  private Contenido cargar(UUID contenidoId) {
    return contenidos.buscar(contenidoId).orElseThrow(() -> noEncontrado(contenidoId));
  }

  /** The operation includes the actor and the content so keys never collide across resources. */
  private static String operacion(Actor actor, UUID contenidoId) {
    return OPERACION_PUBLICAR + ":" + actor.actorId() + ":" + contenidoId;
  }

  private static NotFoundException noEncontrado(UUID contenidoId) {
    return new NotFoundException("CNT-404", "Content not found: " + contenidoId);
  }
}
