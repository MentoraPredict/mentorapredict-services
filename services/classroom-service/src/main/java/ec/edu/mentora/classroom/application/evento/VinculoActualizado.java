package ec.edu.mentora.classroom.application.evento;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Representative link of a student, as projected from the create and revoke events.
 *
 * <p>{@code ocurridoEn} is the business time: a projection only applies a link that is newer than
 * the one it already has.
 */
public record VinculoActualizado(
    UUID vinculoId,
    UUID representanteId,
    UUID estudianteId,
    @Nullable String tipoRelacion,
    boolean vigente,
    Instant ocurridoEn) {

  public VinculoActualizado {
    Objects.requireNonNull(vinculoId, "vinculoId");
    Objects.requireNonNull(representanteId, "representanteId");
    Objects.requireNonNull(estudianteId, "estudianteId");
    Objects.requireNonNull(ocurridoEn, "ocurridoEn");
    if (tipoRelacion != null && tipoRelacion.isBlank()) {
      throw new IllegalArgumentException("The relationship type cannot be blank");
    }
  }
}
