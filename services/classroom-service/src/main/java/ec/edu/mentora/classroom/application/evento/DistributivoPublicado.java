package ec.edu.mentora.classroom.application.evento;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Payload of {@code DistributivoPublicado}: one classroom is born per assignment. */
public record DistributivoPublicado(
    UUID anioId,
    int anioLectivo,
    UUID paraleloId,
    @Nullable String paraleloNombre,
    List<AsignacionDocente> asignaciones) {

  public DistributivoPublicado {
    Objects.requireNonNull(anioId, "anioId");
    Objects.requireNonNull(paraleloId, "paraleloId");
    Objects.requireNonNull(asignaciones, "asignaciones");
    asignaciones = List.copyOf(asignaciones);
    if (anioLectivo <= 0) {
      throw new IllegalArgumentException("The school year must be positive");
    }
  }
}
