package ec.edu.mentora.attendance.application.evento;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Envelope of one consumed event.
 *
 * <p>Until the shared CloudEvents/Avro envelope of MPC-133/MPC-135 is wired, the listener reads the
 * JSON representation with the envelope fields on the root. Both camel-case and lower-case
 * CloudEvents spellings are accepted.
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
