package ec.edu.mentora.classroom.application.evento;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Payload of {@code MatriculaConfirmada}. */
public record MatriculaConfirmada(
    UUID matriculaId, UUID estudianteId, UUID paraleloId, @Nullable String nombreVisible) {

  public MatriculaConfirmada {
    Objects.requireNonNull(matriculaId, "matriculaId");
    Objects.requireNonNull(estudianteId, "estudianteId");
    Objects.requireNonNull(paraleloId, "paraleloId");
    if (nombreVisible != null && nombreVisible.isBlank()) {
      throw new IllegalArgumentException("The visible name cannot be blank");
    }
  }
}
