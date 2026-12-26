package ec.edu.mentora.content.domain;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Audit record of a content that entered quarantine because of its file reference. */
public record Cuarentena(
    UUID id,
    UUID tenantId,
    UUID contenidoId,
    UUID archivoId,
    String motivo,
    @Nullable UUID origenEventoId,
    Instant creadaEn) {

  private static final int MAX_MOTIVO = 500;

  public Cuarentena {
    if (id == null
        || tenantId == null
        || contenidoId == null
        || archivoId == null
        || motivo == null
        || motivo.isBlank()
        || creadaEn == null) {
      throw new IllegalArgumentException("A quarantine record requires content, file and reason");
    }
    if (motivo.length() > MAX_MOTIVO) {
      throw new IllegalArgumentException("The quarantine reason is too long");
    }
  }
}
