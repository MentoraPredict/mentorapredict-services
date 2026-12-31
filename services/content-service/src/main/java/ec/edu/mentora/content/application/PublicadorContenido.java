package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.ContenidoRepository;
import ec.edu.mentora.content.application.port.out.EventoOutboxPort;
import ec.edu.mentora.content.application.port.out.VersionContenidoRepository;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.content.domain.VersionContenido;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Shared publication path of a new immutable content version.
 *
 * <p>Both the REST publication use case and the clean antivirus verdict of an upload saga publish
 * through this component, so the released-file gate, the sequential version number and the outbox
 * event are identical in every path.
 */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Component
public class PublicadorContenido {

  private final ContenidoRepository contenidos;
  private final VersionContenidoRepository versiones;
  private final EventoOutboxPort outbox;
  private final EventosContenido eventos;
  private final AccesoContenido acceso;
  private final CacheContenidoAplicacion cache;

  public PublicadorContenido(
      ContenidoRepository contenidos,
      VersionContenidoRepository versiones,
      EventoOutboxPort outbox,
      EventosContenido eventos,
      AccesoContenido acceso,
      CacheContenidoAplicacion cache) {
    this.contenidos = contenidos;
    this.versiones = versiones;
    this.outbox = outbox;
    this.eventos = eventos;
    this.acceso = acceso;
    this.cache = cache;
  }

  /**
   * Publishes the next immutable version of the content from the current working copy and emits
   * {@code ContenidoPublicado} for the first version or {@code ContenidoVersionado} afterwards.
   */
  public ResultadoVersion publicarSiguiente(
      Contenido actual,
      @Nullable PublicarVersionCommand cmd,
      UUID versionId,
      UUID publicadoPor,
      Instant ahora) {
    acceso.exigirAulaAbierta(actual.aulaId());
    Contenido candidato = aplicarOverrides(actual, cmd, ahora);
    if (candidato.tipo() == TipoContenido.ARCHIVO) {
      acceso.exigirArchivoLiberado(candidato.archivoId());
    }
    Contenido enRevision = candidato.enviarARevision(ahora);
    int numero = versiones.siguienteNumero(actual.id());
    if (numero != actual.ultimaVersion() + 1) {
      throw new ec.edu.mentora.platform.error.ConflictException(
          "CNT-VERSION-CONFLICTO", "The version history is not consistent with the content");
    }
    Contenido publicado = enRevision.publicar(numero, ahora);
    VersionContenido version =
        VersionContenido.desde(versionId, publicado, numero, publicadoPor, ahora);
    if (!contenidos.actualizar(publicado, actual.version())) {
      throw new VersionDesactualizadaException(actual.version(), actual.version());
    }
    versiones.guardar(version);
    outbox.guardar(
        actual.ultimaVersion() == 0
            ? eventos.contenidoPublicado(actual.tenantId(), publicado, version)
            : eventos.contenidoVersionado(actual.tenantId(), publicado, version));
    cache.invalidarAula(actual.tenantId(), actual.aulaId());
    return new ResultadoVersion(version, true);
  }

  private static Contenido aplicarOverrides(
      Contenido actual, @Nullable PublicarVersionCommand cmd, Instant ahora) {
    if (cmd == null) {
      return actual.conCambios(null, null, null, null, null, ahora);
    }
    return actual.conCambios(null, null, cmd.contenidoTexto(), cmd.url(), cmd.archivoId(), ahora);
  }
}
