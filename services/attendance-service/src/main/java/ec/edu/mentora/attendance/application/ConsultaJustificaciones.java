package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.domain.Justification.Status;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Filters and cursor of the justification list. */
@SuppressWarnings("checkstyle:ParameterNumber")
public record ConsultaJustificaciones(
    @Nullable Status estado,
    @Nullable UUID estudianteId,
    @Nullable UUID docenteId,
    @Nullable UUID representanteId,
    int limite,
    @Nullable CursorJustificacion cursor) {

  public ConsultaJustificaciones {
    if (limite < 1) {
      throw new IllegalArgumentException("The page size must be positive");
    }
  }

  /** Keyset cursor of the paginated reads: request instant and justification identifier. */
  public record CursorJustificacion(Instant solicitadaEn, UUID id) {}
}
