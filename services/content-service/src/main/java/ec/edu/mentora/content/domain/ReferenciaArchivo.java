package ec.edu.mentora.content.domain;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Local projection of a file reference owned by file-service.
 *
 * <p>Only the identifier, revision state and descriptive metadata are projected. The bucket, the
 * object key, the physical path and the bytes never enter CNT.
 */
public record ReferenciaArchivo(
    UUID tenantId,
    UUID archivoId,
    EstadoArchivo estado,
    @Nullable String tipoMime,
    @Nullable Long tamanoBytes,
    Instant actualizadoEn) {

  public ReferenciaArchivo {
    if (tenantId == null || archivoId == null || estado == null || actualizadoEn == null) {
      throw new IllegalArgumentException("A file reference requires tenant, id, state and time");
    }
    if (tamanoBytes != null && tamanoBytes < 0) {
      throw new IllegalArgumentException("The file size cannot be negative");
    }
  }

  /** Builds a pending reference for a file not yet confirmed by file-service. */
  public static ReferenciaArchivo pendiente(UUID tenantId, UUID archivoId, Instant ahora) {
    return new ReferenciaArchivo(tenantId, archivoId, EstadoArchivo.PENDIENTE, null, null, ahora);
  }

  /** Returns a copy with a new revision state and metadata. */
  public ReferenciaArchivo conEstado(
      EstadoArchivo nuevoEstado, @Nullable String mime, @Nullable Long tamano, Instant ahora) {
    return new ReferenciaArchivo(tenantId, archivoId, nuevoEstado, mime, tamano, ahora);
  }
}
