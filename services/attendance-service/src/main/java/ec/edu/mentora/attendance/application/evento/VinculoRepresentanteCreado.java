package ec.edu.mentora.attendance.application.evento;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Payload of {@code VinculoRepresentanteCreado}. */
public record VinculoRepresentanteCreado(
    UUID vinculoId, UUID representanteId, UUID estudianteId, @Nullable String tipoRelacion) {

  public VinculoRepresentanteCreado {
    Objects.requireNonNull(vinculoId, "vinculoId");
    Objects.requireNonNull(representanteId, "representanteId");
    Objects.requireNonNull(estudianteId, "estudianteId");
  }
}
