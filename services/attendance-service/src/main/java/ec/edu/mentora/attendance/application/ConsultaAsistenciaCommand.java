package ec.edu.mentora.attendance.application;

import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Filter and page of the attendance scoped by a student or a classroom. */
public record ConsultaAsistenciaCommand(
    @Nullable UUID entidadId, LocalDate desde, LocalDate hasta, int pageSize, String pageToken) {

  public ConsultaAsistenciaCommand {
    if (desde == null || hasta == null) {
      throw new IllegalArgumentException("A read requires its date range");
    }
    if (desde.isAfter(hasta)) {
      throw new IllegalArgumentException("The date range is inverted");
    }
  }

  public ConsultaAsistenciaCommand conEntidad(UUID id) {
    return new ConsultaAsistenciaCommand(id, desde, hasta, pageSize, pageToken);
  }
}
