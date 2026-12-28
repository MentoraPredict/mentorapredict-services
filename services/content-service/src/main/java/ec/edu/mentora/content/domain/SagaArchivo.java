package ec.edu.mentora.content.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Upload session and antivirus review saga of one content file reference.
 *
 * <p>The aggregate only knows the opaque file, content and institution identifiers, the declared
 * SHA-256 hash, the allowed MIME type and size, and the deadlines of the link and the verdict. It
 * never stores the bucket, the object key, a physical path or any byte of the file: those belong to
 * file-service and S3. A signed link is single-use and expires; a clean verdict publishes once,
 * while a rejection, removal or timeout moves the saga and its content to quarantine forever.
 */
@SuppressWarnings({
  "checkstyle:ParameterNumber",
  "checkstyle:CyclomaticComplexity",
  "checkstyle:ClassFanOutComplexity"
})
public record SagaArchivo(
    UUID id,
    UUID tenantId,
    UUID contenidoId,
    UUID archivoId,
    EstadoSagaArchivo estado,
    long version,
    String hashSha256,
    String tipoMime,
    long tamanoBytes,
    int intentosAnalisis,
    Instant creadaEn,
    Instant enlaceExpiraEn,
    @Nullable Instant enlaceUsadoEn,
    @Nullable Instant analisisSolicitadoEn,
    Instant plazoVeredictoEn,
    @Nullable Instant resueltaEn,
    @Nullable String motivoCierre,
    Instant actualizadoEn) {

  private static final Pattern HASH_SHA256 = Pattern.compile("^[0-9a-f]{64}$");
  private static final int MAX_MOTIVO = 500;
  private static final int MAX_MIME = 200;

  public SagaArchivo {
    if (id == null
        || tenantId == null
        || contenidoId == null
        || archivoId == null
        || estado == null
        || hashSha256 == null
        || tipoMime == null
        || creadaEn == null
        || enlaceExpiraEn == null
        || plazoVeredictoEn == null
        || actualizadoEn == null) {
      throw new IllegalArgumentException("An upload saga requires its identity, state and times");
    }
    if (version < 0) {
      throw new IllegalArgumentException("The upload saga version cannot be negative");
    }
    hashSha256 = hashSha256.trim().toLowerCase(Locale.ROOT);
    if (!HASH_SHA256.matcher(hashSha256).matches()) {
      throw new IllegalArgumentException("The declared SHA-256 hash must have 64 hex digits");
    }
    tipoMime = normalizarMime(tipoMime);
    if (tamanoBytes <= 0) {
      throw new IllegalArgumentException("The declared file size must be positive");
    }
    if (intentosAnalisis < 0) {
      throw new IllegalArgumentException("The analysis request count cannot be negative");
    }
    if (enlaceExpiraEn.isBefore(creadaEn) || plazoVeredictoEn.isBefore(creadaEn)) {
      throw new IllegalArgumentException("The upload deadlines cannot precede the saga");
    }
    if (enlaceUsadoEn != null
        && (enlaceUsadoEn.isBefore(creadaEn) || !enlaceUsadoEn.isBefore(enlaceExpiraEn))) {
      throw new IllegalArgumentException("The link use must fall inside its validity window");
    }
    if (actualizadoEn.isBefore(creadaEn)) {
      throw new IllegalArgumentException("The saga update cannot precede its creation");
    }
    validarCierre(estado, resueltaEn, motivoCierre);
  }

  /**
   * Starts a saga with a fresh signed link but without an analysis request yet: the request is
   * emitted only when the upload is confirmed.
   */
  public static SagaArchivo emitida(
      UUID id,
      UUID tenantId,
      UUID contenidoId,
      UUID archivoId,
      String hashSha256,
      String tipoMime,
      long tamanoBytes,
      Instant ahora,
      Instant enlaceExpiraEn,
      Instant plazoVeredictoEn) {
    return new SagaArchivo(
        id,
        tenantId,
        contenidoId,
        archivoId,
        EstadoSagaArchivo.ENLACE_EMITIDO,
        0L,
        hashSha256,
        tipoMime,
        tamanoBytes,
        0,
        ahora,
        enlaceExpiraEn,
        null,
        null,
        plazoVeredictoEn,
        null,
        null,
        ahora);
  }

  /** True while the antivirus verdict has not arrived. */
  public boolean esperaVeredicto() {
    return estado.esperaVeredicto();
  }

  /** True when the link was never used and is still valid at the given moment. */
  public boolean enlaceVigenteEn(Instant momento) {
    return esperaVeredicto()
        && enlaceUsadoEn == null
        && !momento.isBefore(creadaEn)
        && momento.isBefore(enlaceExpiraEn);
  }

  /**
   * True when the current deadline has been reached: the link expiry while the upload has not been
   * confirmed, or the verdict deadline while the file is being analyzed.
   */
  public boolean vencidaEn(Instant momento) {
    return switch (estado) {
      case ENLACE_EMITIDO -> !momento.isBefore(enlaceExpiraEn);
      case EN_ANALISIS -> !momento.isBefore(plazoVeredictoEn);
      default -> false;
    };
  }

  /** True when the analysis is in progress and still has an automatic retry available. */
  public boolean puedeReintentar(int maxReintentos) {
    return estado == EstadoSagaArchivo.EN_ANALISIS
        && intentosAnalisis >= 1
        && intentosAnalisis <= maxReintentos;
  }

  /**
   * Confirms the single upload of the signed link: starts the verdict deadline and counts the first
   * analysis request. The link must be unused, valid at the given moment and the saga must still be
   * open.
   */
  public SagaArchivo conSubida(Instant momento, Instant nuevoPlazoVeredicto) {
    if (!esperaVeredicto()) {
      throw new IllegalStateException("The upload saga already reached a verdict");
    }
    if (enlaceUsadoEn != null) {
      throw new IllegalStateException("The signed upload link was already used");
    }
    if (momento.isBefore(creadaEn) || !momento.isBefore(enlaceExpiraEn)) {
      throw new IllegalStateException("The signed upload link is not valid at this moment");
    }
    if (nuevoPlazoVeredicto == null || !nuevoPlazoVeredicto.isAfter(momento)) {
      throw new IllegalArgumentException("The verdict deadline must be after the upload");
    }
    return new SagaArchivo(
        id,
        tenantId,
        contenidoId,
        archivoId,
        EstadoSagaArchivo.EN_ANALISIS,
        version + 1,
        hashSha256,
        tipoMime,
        tamanoBytes,
        1,
        creadaEn,
        enlaceExpiraEn,
        momento,
        momento,
        nuevoPlazoVeredicto,
        null,
        null,
        momento);
  }

  /**
   * Issues a fresh signed link for an unjudged upload that was never used. The request replaces the
   * previous link parameters and restarts the analysis request count.
   */
  public SagaArchivo reemitirEnlace(
      Instant momento,
      Instant nuevaExpiracion,
      Instant nuevoPlazoVeredicto,
      String nuevoHashSha256,
      String nuevoTipoMime,
      long nuevoTamanoBytes) {
    if (!esperaVeredicto()) {
      throw new IllegalStateException("A resolved upload saga cannot issue a new link");
    }
    if (enlaceUsadoEn != null) {
      throw new IllegalStateException("The signed upload link was already used");
    }
    if (!nuevaExpiracion.isAfter(momento) || !nuevoPlazoVeredicto.isAfter(momento)) {
      throw new IllegalArgumentException("The new deadlines must be in the future");
    }
    return new SagaArchivo(
        id,
        tenantId,
        contenidoId,
        archivoId,
        EstadoSagaArchivo.ENLACE_EMITIDO,
        version + 1,
        nuevoHashSha256,
        nuevoTipoMime,
        nuevoTamanoBytes,
        0,
        creadaEn,
        nuevaExpiracion,
        null,
        null,
        nuevoPlazoVeredicto,
        null,
        null,
        momento);
  }

  /** Schedules another analysis request after the previous verdict deadline elapsed. */
  public SagaArchivo conReintento(Instant momento, Instant nuevoPlazo) {
    if (estado != EstadoSagaArchivo.EN_ANALISIS) {
      throw new IllegalStateException("Only an analysis in progress can be retried");
    }
    if (!nuevoPlazo.isAfter(momento)) {
      throw new IllegalArgumentException("The new verdict deadline must be in the future");
    }
    if (momento.isBefore(creadaEn)) {
      throw new IllegalArgumentException("The retry cannot precede the saga");
    }
    return new SagaArchivo(
        id,
        tenantId,
        contenidoId,
        archivoId,
        EstadoSagaArchivo.EN_ANALISIS,
        version + 1,
        hashSha256,
        tipoMime,
        tamanoBytes,
        intentosAnalisis + 1,
        creadaEn,
        enlaceExpiraEn,
        enlaceUsadoEn,
        momento,
        nuevoPlazo,
        null,
        null,
        momento);
  }

  /** Marks the saga as published. Replaying a clean verdict returns the same published saga. */
  public SagaArchivo resolverLimpio(Instant momento) {
    if (estado == EstadoSagaArchivo.PUBLICADO) {
      return this;
    }
    if (estado == EstadoSagaArchivo.EN_CUARENTENA) {
      throw new IllegalStateException("A quarantined file cannot be published");
    }
    if (estado == EstadoSagaArchivo.ENLACE_EMITIDO) {
      throw new IllegalStateException("A clean verdict requires a confirmed upload");
    }
    if (momento.isBefore(creadaEn)) {
      throw new IllegalArgumentException("The verdict cannot precede the saga");
    }
    return new SagaArchivo(
        id,
        tenantId,
        contenidoId,
        archivoId,
        EstadoSagaArchivo.PUBLICADO,
        version + 1,
        hashSha256,
        tipoMime,
        tamanoBytes,
        intentosAnalisis,
        creadaEn,
        enlaceExpiraEn,
        enlaceUsadoEn,
        analisisSolicitadoEn,
        plazoVeredictoEn,
        momento,
        null,
        momento);
  }

  /**
   * Marks the saga as quarantined. Once quarantined a clean verdict can never publish the content;
   * repeating the quarantine keeps the first reason and state.
   */
  public SagaArchivo resolverCuarentena(Instant momento, String motivo) {
    if (estado == EstadoSagaArchivo.EN_CUARENTENA) {
      return this;
    }
    if (motivo == null || motivo.isBlank() || motivo.length() > MAX_MOTIVO) {
      throw new IllegalArgumentException("The quarantine reason must have 1 to 500 characters");
    }
    if (momento.isBefore(creadaEn)) {
      throw new IllegalArgumentException("The verdict cannot precede the saga");
    }
    return new SagaArchivo(
        id,
        tenantId,
        contenidoId,
        archivoId,
        EstadoSagaArchivo.EN_CUARENTENA,
        version + 1,
        hashSha256,
        tipoMime,
        tamanoBytes,
        intentosAnalisis,
        creadaEn,
        enlaceExpiraEn,
        enlaceUsadoEn,
        analisisSolicitadoEn,
        plazoVeredictoEn,
        momento,
        motivo,
        momento);
  }

  private static void validarCierre(
      EstadoSagaArchivo estado, @Nullable Instant resueltaEn, @Nullable String motivoCierre) {
    if (estado.esperaVeredicto()) {
      if (resueltaEn != null || motivoCierre != null) {
        throw new IllegalArgumentException("An open upload saga cannot carry a closing verdict");
      }
      return;
    }
    if (resueltaEn == null) {
      throw new IllegalArgumentException("A resolved upload saga requires its resolution time");
    }
    if (estado == EstadoSagaArchivo.PUBLICADO && motivoCierre != null) {
      throw new IllegalArgumentException(
          "A published upload saga cannot carry a quarantine reason");
    }
    if (estado == EstadoSagaArchivo.EN_CUARENTENA
        && (motivoCierre == null || motivoCierre.isBlank() || motivoCierre.length() > MAX_MOTIVO)) {
      throw new IllegalArgumentException("A quarantined upload saga requires its reason");
    }
  }

  private static String normalizarMime(String valor) {
    String limpio = valor.trim().toLowerCase(Locale.ROOT);
    if (limpio.isEmpty() || limpio.length() > MAX_MIME) {
      throw new IllegalArgumentException("The MIME type must have 1 to 200 characters");
    }
    return limpio;
  }
}
