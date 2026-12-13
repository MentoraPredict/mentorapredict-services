package ec.edu.mentora.classroom.application.asistencia;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Registers the whole roll call of a classroom and date in one atomic operation. */
public record RegistrarPaseDeListaRemota(
    UUID aulaId,
    LocalDate fecha,
    String idempotencyKey,
    List<ItemSincronizacionRemota> items,
    String autorizacion) {

  public RegistrarPaseDeListaRemota {
    items = List.copyOf(items);
  }
}
