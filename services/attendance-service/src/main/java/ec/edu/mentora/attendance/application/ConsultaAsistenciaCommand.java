package ec.edu.mentora.attendance.application;

import java.time.LocalDate;
import java.util.UUID;

/** Filter and page of the attendance scoped by a student or a classroom. */
public record ConsultaAsistenciaCommand(
    UUID entidadId, LocalDate desde, LocalDate hasta, int pageSize, String pageToken) {

  public ConsultaAsistenciaCommand {
    if (entidadId == null || desde == null || hasta == null) {
      throw new IllegalArgumentException("A read requires its scope and date range");
    }
    if (desde.isAfter(hasta)) {
      throw new IllegalArgumentException("The date range is inverted");
    }
  }
}
