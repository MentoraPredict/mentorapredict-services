package ec.edu.mentora.classroom.application.proyeccion;

import java.util.Objects;
import java.util.UUID;

/** Minimal person data the classroom needs. */
public record PersonaProyectada(UUID personaId, String nombreVisible, long version) {

  public PersonaProyectada {
    Objects.requireNonNull(personaId, "personaId");
    Objects.requireNonNull(nombreVisible, "nombreVisible");
    if (nombreVisible.isBlank()) {
      throw new IllegalArgumentException("The visible name cannot be blank");
    }
    if (version <= 0) {
      throw new IllegalArgumentException("The person version must be positive");
    }
  }
}
