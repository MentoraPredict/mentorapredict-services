package ec.edu.mentora.classroom.application.evento;

import java.util.Objects;
import java.util.UUID;

/** One subject and its titular teacher inside a published teaching distribution. */
public record AsignacionDocente(UUID asignaturaId, String asignaturaNombre, UUID docenteId) {

  public AsignacionDocente {
    Objects.requireNonNull(asignaturaId, "asignaturaId");
    Objects.requireNonNull(asignaturaNombre, "asignaturaNombre");
    Objects.requireNonNull(docenteId, "docenteId");
    if (asignaturaNombre.isBlank()) {
      throw new IllegalArgumentException("The subject name cannot be blank");
    }
  }
}
