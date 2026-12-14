package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One offline roll call captured by an authorized device and synchronized later. */
public record SincronizacionCommand(
    UUID sesionId, String idempotencyKey, List<ItemSincronizacion> items) {

  public SincronizacionCommand {
    if (sesionId == null) {
      throw new IllegalArgumentException("The session is required");
    }
    if (idempotencyKey == null || idempotencyKey.isBlank()) {
      throw new IllegalArgumentException("The Idempotency-Key is required");
    }
    if (items == null || items.isEmpty()) {
      throw new IllegalArgumentException("The synchronization needs at least one record");
    }
    items = List.copyOf(items);
  }

  /** One record of the batch. The client identifier makes a retry idempotent. */
  public record ItemSincronizacion(
      UUID clientRecordId,
      UUID estudianteId,
      EstadoAsistencia estado,
      @Nullable Instant dispositivoRegistradoEn,
      @Nullable Integer dispositivoOffsetMinutos) {

    public ItemSincronizacion {
      if (clientRecordId == null || estudianteId == null || estado == null) {
        throw new IllegalArgumentException(
            "A synchronized record requires its identifiers and state");
      }
    }
  }
}
