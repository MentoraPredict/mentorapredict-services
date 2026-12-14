package ec.edu.mentora.attendance.application.evento;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Payload of {@code VinculoRepresentanteRevocado}. */
public record VinculoRepresentanteRevocado(
    UUID vinculoId, UUID representanteId, UUID estudianteId, @Nullable String motivo) {

  public VinculoRepresentanteRevocado {
    Objects.requireNonNull(vinculoId, "vinculoId");
    Objects.requireNonNull(representanteId, "representanteId");
    Objects.requireNonNull(estudianteId, "estudianteId");
  }
}
