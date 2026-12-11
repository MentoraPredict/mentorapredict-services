package ec.edu.mentora.classroom.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Unit of the programme of a classroom.
 *
 * <p>The position {@code orden} is unique inside the classroom and defines the order in which the
 * students see the units. A unit may cover a date range, and an unfinished range is open.
 */
public record Unidad(
    UUID id,
    UUID aulaId,
    String titulo,
    @Nullable String descripcion,
    int orden,
    @Nullable LocalDate iniciaEn,
    @Nullable LocalDate terminaEn,
    Instant creadaEn) {

  public Unidad {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(aulaId, "aulaId");
    Objects.requireNonNull(titulo, "titulo");
    Objects.requireNonNull(creadaEn, "creadaEn");
    if (titulo.isBlank()) {
      throw new IllegalArgumentException("The unit title cannot be blank");
    }
    if (orden <= 0) {
      throw new IllegalArgumentException("The unit position must be positive: " + orden);
    }
    if (iniciaEn != null && terminaEn != null && terminaEn.isBefore(iniciaEn)) {
      throw new IllegalArgumentException("A unit cannot end before it starts");
    }
  }
}
