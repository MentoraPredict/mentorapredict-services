package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.application.SincronizacionCommand.ItemSincronizacion;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Online roll call of a classroom and date. */
public record PaseDeListaCommand(
    UUID aulaId, LocalDate fecha, String idempotencyKey, List<ItemSincronizacion> items) {

  public PaseDeListaCommand {
    if (aulaId == null || fecha == null) {
      throw new IllegalArgumentException("The classroom and date are required");
    }
    if (idempotencyKey == null || idempotencyKey.isBlank()) {
      throw new IllegalArgumentException("The Idempotency-Key is required");
    }
    if (items == null || items.isEmpty()) {
      throw new IllegalArgumentException("The roll call needs at least one record");
    }
    items = List.copyOf(items);
  }
}
