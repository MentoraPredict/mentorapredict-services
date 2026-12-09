package ec.edu.mentora.classroom.application.evento;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Envelope of one consumed event.
 *
 * <p>It carries the identifiers every consumer log and every inbox row needs. The wire format is
 * the CloudEvents envelope of DOC-ARQ-05 section 3.1; the implementation of that envelope belongs
 * to MPC-133, so the current listener reads its JSON representation.
 */
public record EventoCabecera(
    UUID id, String tipo, UUID tenantId, String correlationId, Instant ocurridoEn) {

  public EventoCabecera {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(tipo, "tipo");
    Objects.requireNonNull(tenantId, "tenantId");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(ocurridoEn, "ocurridoEn");
    if (tipo.isBlank()) {
      throw new IllegalArgumentException("The event type cannot be blank");
    }
    if (correlationId.isBlank()) {
      throw new IllegalArgumentException("The correlation id cannot be blank");
    }
  }
}
