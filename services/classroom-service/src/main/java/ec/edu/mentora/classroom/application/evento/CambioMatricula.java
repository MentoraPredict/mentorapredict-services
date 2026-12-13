package ec.edu.mentora.classroom.application.evento;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One enrollment change of a student in a section.
 *
 * <p>{@code ocurridoEn} is the business time of the event: a projection only applies a change that
 * is newer than the one it already has, which is what makes a late delivery harmless.
 */
public record CambioMatricula(
    UUID estudianteId,
    UUID paraleloId,
    EstadoMatricula estado,
    @Nullable String nombreVisible,
    Instant ocurridoEn) {

  public CambioMatricula {
    Objects.requireNonNull(estudianteId, "estudianteId");
    Objects.requireNonNull(paraleloId, "paraleloId");
    Objects.requireNonNull(estado, "estado");
    Objects.requireNonNull(ocurridoEn, "ocurridoEn");
  }
}
