package ec.edu.mentora.classroom.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Entry of the calendar of a classroom. */
public record ActividadCalendario(
    UUID id,
    UUID aulaId,
    String titulo,
    @Nullable String descripcion,
    TipoActividadCalendario tipo,
    Instant inicioEn,
    Instant finEn,
    boolean todoElDia,
    UUID creadaPor,
    Instant creadaEn) {

  public ActividadCalendario {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(aulaId, "aulaId");
    Objects.requireNonNull(titulo, "titulo");
    Objects.requireNonNull(tipo, "tipo");
    Objects.requireNonNull(inicioEn, "inicioEn");
    Objects.requireNonNull(finEn, "finEn");
    Objects.requireNonNull(creadaPor, "creadaPor");
    Objects.requireNonNull(creadaEn, "creadaEn");
    if (titulo.isBlank()) {
      throw new IllegalArgumentException("The calendar entry title cannot be blank");
    }
    if (finEn.isBefore(inicioEn)) {
      throw new IllegalArgumentException("A calendar entry cannot end before it starts");
    }
  }
}
