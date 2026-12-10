package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Filter and page of the attendance of one session. */
public record ConsultaSesionCommand(
    UUID sesionId, @Nullable EstadoAsistencia estado, int pageSize, @Nullable String pageToken) {

  public ConsultaSesionCommand {
    if (sesionId == null) {
      throw new IllegalArgumentException("The session is required");
    }
  }
}
