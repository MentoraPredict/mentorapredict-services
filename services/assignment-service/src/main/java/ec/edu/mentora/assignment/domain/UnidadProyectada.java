package ec.edu.mentora.assignment.domain;

import java.time.Instant;
import java.util.UUID;

/** Local projection of a published classroom unit, built from {@code mp.aul.unidad.v1}. */
public record UnidadProyectada(
    UUID unidadId, UUID aulaId, String titulo, int orden, Instant publicadaEn) {

  public UnidadProyectada {
    if (unidadId == null || aulaId == null || titulo == null || publicadaEn == null) {
      throw new IllegalArgumentException("A unit projection requires id, classroom and time");
    }
  }
}
