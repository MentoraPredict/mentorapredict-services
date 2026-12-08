package ec.edu.mentora.classroom.application.evento;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Payload of {@code ParaleloCreado}. */
public record ParaleloCreado(
    UUID paraleloId, UUID anioId, int anioLectivo, String nombre, @Nullable UUID tutorId) {

  public ParaleloCreado {
    Objects.requireNonNull(paraleloId, "paraleloId");
    Objects.requireNonNull(anioId, "anioId");
    Objects.requireNonNull(nombre, "nombre");
    if (nombre.isBlank()) {
      throw new IllegalArgumentException("The section name cannot be blank");
    }
  }
}
