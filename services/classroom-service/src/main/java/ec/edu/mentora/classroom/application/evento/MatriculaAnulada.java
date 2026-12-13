package ec.edu.mentora.classroom.application.evento;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Payload of {@code MatriculaAnulada}. */
public record MatriculaAnulada(
    UUID matriculaId, UUID estudianteId, UUID paraleloId, @Nullable String motivo) {

  public MatriculaAnulada {
    Objects.requireNonNull(matriculaId, "matriculaId");
    Objects.requireNonNull(estudianteId, "estudianteId");
    Objects.requireNonNull(paraleloId, "paraleloId");
    if (motivo != null && motivo.isBlank()) {
      throw new IllegalArgumentException("The cancellation reason cannot be blank");
    }
  }
}
