package ec.edu.mentora.classroom.application.asistencia;

import java.util.List;

/** Applies an offline roll call batch, idempotent by the caller's Idempotency-Key. */
public record SincronizarAsistenciaRemota(
    java.util.UUID sesionId,
    String idempotencyKey,
    List<ItemSincronizacionRemota> items,
    String autorizacion) {

  public SincronizarAsistenciaRemota {
    items = List.copyOf(items);
  }
}
