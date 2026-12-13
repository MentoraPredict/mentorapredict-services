package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Command to correct an attendance record using optimistic concurrency. */
public record CorreccionAsistenciaCommand(
    UUID registroId,
    EstadoAsistencia estado,
    long versionEsperada,
    @Nullable Instant dispositivoRegistradoEn,
    @Nullable Integer dispositivoOffsetMinutos) {

  public CorreccionAsistenciaCommand {
    if (registroId == null || estado == null) {
      throw new IllegalArgumentException("A correction requires its record and state");
    }
    if (versionEsperada < 0) {
      throw new IllegalArgumentException("The expected version cannot be negative");
    }
  }
}
