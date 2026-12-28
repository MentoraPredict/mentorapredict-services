package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ContenidoRepository;
import ec.edu.mentora.content.application.port.out.FirmadorEnlacesSubida;
import ec.edu.mentora.content.application.port.out.FirmadorEnlacesSubida.EnlaceFirmado;
import ec.edu.mentora.content.application.port.out.ReferenciaArchivoRepository;
import ec.edu.mentora.content.application.port.out.SagaArchivoRepository;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.EstadoSagaArchivo;
import ec.edu.mentora.content.domain.PoliticaArchivos;
import ec.edu.mentora.content.domain.ReferenciaArchivo;
import ec.edu.mentora.content.domain.SagaArchivo;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.error.ValidationException;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues a signed single-use PUT link for the file of a content and starts its review saga.
 *
 * <p>The service validates the content ownership, the allowed MIME type and size, the declared
 * SHA-256 hash, registers the pending file reference, signs the link with the server-derived object
 * key. The analysis command is emitted only when the upload is confirmed. It never moves or reads
 * file bytes.
 */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Service
public class EnlaceSubidaService {

  private static final Pattern HASH_SHA256 = Pattern.compile("^[0-9a-fA-F]{64}$");

  private final ContenidoRepository contenidos;
  private final ReferenciaArchivoRepository archivos;
  private final SagaArchivoRepository sagas;
  private final FirmadorEnlacesSubida firmador;
  private final AccesoContenido acceso;
  private final ClockProvider reloj;
  private final IdGenerator ids;
  private final Duration vigenciaEnlace;
  private final Duration plazoVeredicto;

  @SuppressFBWarnings(
      value = "CT_CONSTRUCTOR_THROW",
      justification = "Fail-fast validation of the configured saga deadlines.")
  public EnlaceSubidaService(
      ContenidoRepository contenidos,
      ReferenciaArchivoRepository archivos,
      SagaArchivoRepository sagas,
      FirmadorEnlacesSubida firmador,
      AccesoContenido acceso,
      ClockProvider reloj,
      IdGenerator ids,
      @Value("${cnt.saga.vigencia-enlace:PT5M}") Duration vigenciaEnlace,
      @Value("${cnt.saga.plazo-veredicto:PT10M}") Duration plazoVeredicto) {
    if (vigenciaEnlace.isNegative()
        || vigenciaEnlace.isZero()
        || plazoVeredicto.isNegative()
        || plazoVeredicto.isZero()) {
      throw new IllegalArgumentException("The upload saga deadlines must be positive");
    }
    this.contenidos = contenidos;
    this.archivos = archivos;
    this.sagas = sagas;
    this.firmador = firmador;
    this.acceso = acceso;
    this.reloj = reloj;
    this.ids = ids;
    this.vigenciaEnlace = vigenciaEnlace;
    this.plazoVeredicto = plazoVeredicto;
  }

  /** Issues the signed link for the file of a content owned by the actor. */
  @Transactional
  public ResultadoEnlaceSubida emitir(
      UUID contenidoId, EmitirEnlaceSubidaCommand cmd, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(), () -> emitirEnTenant(contenidoId, cmd, actor));
  }

  private ResultadoEnlaceSubida emitirEnTenant(
      UUID contenidoId, EmitirEnlaceSubidaCommand cmd, Actor actor) {
    Contenido contenido =
        contenidos
            .buscarParaActualizar(contenidoId)
            .orElseThrow(
                () -> new NotFoundException("CNT-404", "Content not found: " + contenidoId));
    acceso.exigirPropietario(actor, contenido);
    UUID archivoId = exigirArchivoDelContenido(contenido);
    String mime = PoliticaArchivos.validarTipoMime(cmd.tipoMime());
    long tamano = PoliticaArchivos.validarTamano(cmd.tamanoBytes());
    String hash = validarHash(cmd.hashSha256());
    Instant ahora = reloj.clock().instant();
    SagaArchivo saga =
        prepararSaga(actor.tenantId(), contenidoId, archivoId, mime, tamano, hash, ahora);
    EnlaceFirmado enlace =
        firmador.firmarPut(
            actor.tenantId(), contenidoId, archivoId, mime, tamano, ahora, saga.enlaceExpiraEn());
    sagas.guardar(saga);
    archivos.guardar(
        new ReferenciaArchivo(
            actor.tenantId(), archivoId, EstadoArchivo.PENDIENTE, mime, tamano, ahora));
    return new ResultadoEnlaceSubida(saga, enlace);
  }

  private SagaArchivo prepararSaga(
      UUID tenantId,
      UUID contenidoId,
      UUID archivoId,
      String mime,
      long tamano,
      String hash,
      Instant ahora) {
    Optional<SagaArchivo> existente = sagas.buscarPorArchivo(archivoId);
    if (existente.isPresent()) {
      return reemitir(existente.get(), contenidoId, mime, tamano, hash, ahora);
    }
    EstadoArchivo estadoReferencia = acceso.estadoArchivo(archivoId);
    if (estadoReferencia.bloqueaPublicacion()) {
      throw new ArchivoEnCuarentenaException(
          "The referenced file is not available for a new upload: " + archivoId);
    }
    if (estadoReferencia.liberado()) {
      throw new ConflictException(
          "CNT-ENLACE-ARCHIVO", "The referenced file is already released: " + archivoId);
    }
    return SagaArchivo.emitida(
        ids.newId(),
        tenantId,
        contenidoId,
        archivoId,
        hash,
        mime,
        tamano,
        ahora,
        ahora.plus(vigenciaEnlace),
        ahora.plus(plazoVeredicto));
  }

  private SagaArchivo reemitir(
      SagaArchivo previa, UUID contenidoId, String mime, long tamano, String hash, Instant ahora) {
    if (!previa.contenidoId().equals(contenidoId)) {
      throw new ConflictException(
          "CNT-ENLACE-CONTENIDO", "The file reference belongs to another content");
    }
    if (previa.estado() == EstadoSagaArchivo.EN_CUARENTENA) {
      throw new ArchivoEnCuarentenaException(
          "The upload saga of the file is quarantined and cannot issue another link");
    }
    if (previa.estado() == EstadoSagaArchivo.PUBLICADO) {
      throw new ConflictException(
          "CNT-ENLACE-RESUELTA", "The upload saga of the file is already resolved");
    }
    if (previa.enlaceUsadoEn() != null) {
      throw new ConflictException("CNT-ENLACE-USADO", "The signed upload link was already used");
    }
    try {
      return previa.reemitirEnlace(
          ahora, ahora.plus(vigenciaEnlace), ahora.plus(plazoVeredicto), hash, mime, tamano);
    } catch (IllegalStateException ex) {
      throw new ConflictException(
          "CNT-ENLACE-RESUELTA",
          ex.getMessage() == null ? "The upload saga cannot issue another link" : ex.getMessage());
    }
  }

  private static UUID exigirArchivoDelContenido(Contenido contenido) {
    if (contenido.tipo() != TipoContenido.ARCHIVO || contenido.archivoId() == null) {
      throw new ValidationException(
          "CNT-ENLACE-TIPO", "Signed upload links are only issued for file contents");
    }
    return contenido.archivoId();
  }

  private static String validarHash(String hash) {
    if (hash == null || !HASH_SHA256.matcher(hash.trim()).matches()) {
      throw new IllegalArgumentException("The declared SHA-256 hash must have 64 hex digits");
    }
    return hash.trim().toLowerCase(Locale.ROOT);
  }
}
