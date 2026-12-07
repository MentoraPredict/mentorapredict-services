package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.evento.EstadoPeriodo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Academic period projected from the open and close events. */
public record PeriodoProyectado(
    UUID periodoId,
    UUID anioId,
    int anioLectivo,
    @Nullable String tipo,
    @Nullable LocalDate iniciaEn,
    @Nullable LocalDate terminaEn,
    EstadoPeriodo estado,
    Instant ocurridoEn) {

  public PeriodoProyectado {
    Objects.requireNonNull(periodoId, "periodoId");
    Objects.requireNonNull(anioId, "anioId");
    Objects.requireNonNull(estado, "estado");
    Objects.requireNonNull(ocurridoEn, "ocurridoEn");
    if (anioLectivo <= 0) {
      throw new IllegalArgumentException("The school year must be positive");
    }
  }
}
