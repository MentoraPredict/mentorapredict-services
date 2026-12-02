package ec.edu.mentora.classroom.application.evento;

import java.util.Objects;
import java.util.UUID;

/** Payload of {@code PeriodoCerrado}. */
public record PeriodoCerrado(UUID periodoId, UUID anioId, int anioLectivo) {

  public PeriodoCerrado {
    Objects.requireNonNull(periodoId, "periodoId");
    Objects.requireNonNull(anioId, "anioId");
  }
}
