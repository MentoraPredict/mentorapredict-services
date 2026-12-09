package ec.edu.mentora.classroom.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Aggregated activity of one classroom during one hour.
 *
 * <p>The hour is the start of the bucket in UTC. The record never contains a student identifier: an
 * activity event is a counter of the classroom, not the trace of a person.
 */
public record ActividadHora(
    UUID aulaId,
    Instant hora,
    ContadoresActividad contadores,
    Instant actualizadaEn,
    boolean publicada) {

  public ActividadHora {
    Objects.requireNonNull(aulaId, "aulaId");
    Objects.requireNonNull(hora, "hora");
    Objects.requireNonNull(contadores, "contadores");
    Objects.requireNonNull(actualizadaEn, "actualizadaEn");
  }
}
