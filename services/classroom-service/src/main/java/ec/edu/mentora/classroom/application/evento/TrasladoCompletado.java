package ec.edu.mentora.classroom.application.evento;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Payload of {@code TrasladoCompletado}: the student leaves one section and joins another. */
public record TrasladoCompletado(
    UUID trasladoId,
    UUID estudianteId,
    UUID paraleloAnteriorId,
    UUID paraleloNuevoId,
    @Nullable String nombreVisible) {

  public TrasladoCompletado {
    Objects.requireNonNull(trasladoId, "trasladoId");
    Objects.requireNonNull(estudianteId, "estudianteId");
    Objects.requireNonNull(paraleloAnteriorId, "paraleloAnteriorId");
    Objects.requireNonNull(paraleloNuevoId, "paraleloNuevoId");
  }
}
