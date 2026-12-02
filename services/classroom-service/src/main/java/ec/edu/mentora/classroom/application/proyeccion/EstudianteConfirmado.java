package ec.edu.mentora.classroom.application.proyeccion;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A student that is enrolled in one section and must appear in its classrooms. */
public record EstudianteConfirmado(UUID estudianteId, @Nullable String nombreVisible) {

  public EstudianteConfirmado {
    Objects.requireNonNull(estudianteId, "estudianteId");
    if (nombreVisible != null && nombreVisible.isBlank()) {
      throw new IllegalArgumentException("The visible name cannot be blank");
    }
  }
}
