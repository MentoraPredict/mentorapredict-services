package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Command to record one student state inside a session. */
public record RegistroAsistenciaCommand(
    UUID sesionId,
    UUID estudianteId,
    EstadoAsistencia estado,
    @Nullable String idempotencyKey,
    @Nullable Instant dispositivoRegistradoEn,
    @Nullable Integer dispositivoOffsetMinutos) {

  public RegistroAsistenciaCommand {
    if (sesionId == null || estudianteId == null || estado == null) {
      throw new IllegalArgumentException("A record requires its session, student and state");
    }
  }
}
