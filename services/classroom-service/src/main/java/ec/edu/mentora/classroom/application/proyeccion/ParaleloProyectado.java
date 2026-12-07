package ec.edu.mentora.classroom.application.proyeccion;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Section (paralelo) of a school year. */
public record ParaleloProyectado(
    UUID paraleloId, UUID anioId, int anioLectivo, String nombre, @Nullable UUID tutorId) {

  public ParaleloProyectado {
    Objects.requireNonNull(paraleloId, "paraleloId");
    Objects.requireNonNull(anioId, "anioId");
    Objects.requireNonNull(nombre, "nombre");
    if (nombre.isBlank()) {
      throw new IllegalArgumentException("The section name cannot be blank");
    }
  }
}
