package ec.edu.mentora.classroom.application.evento;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Payload of {@code PeriodoAbierto}. */
public record PeriodoAbierto(
    UUID periodoId,
    UUID anioId,
    int anioLectivo,
    String tipo,
    @Nullable LocalDate iniciaEn,
    @Nullable LocalDate terminaEn) {

  public PeriodoAbierto {
    Objects.requireNonNull(periodoId, "periodoId");
    Objects.requireNonNull(anioId, "anioId");
    Objects.requireNonNull(tipo, "tipo");
    if (tipo.isBlank()) {
      throw new IllegalArgumentException("The period type cannot be blank");
    }
  }
}
