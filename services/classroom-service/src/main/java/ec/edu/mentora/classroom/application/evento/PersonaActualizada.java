package ec.edu.mentora.classroom.application.evento;

import java.util.Objects;
import java.util.UUID;

/** Payload of {@code PersonaActualizada}: the minimum name the classroom projects. */
public record PersonaActualizada(UUID personaId, String nombreVisible, long version) {

  public PersonaActualizada {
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
