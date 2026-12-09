package ec.edu.mentora.attendance.domain;

import java.time.Instant;
import java.util.UUID;

public record RegistroAsistencia(
    UUID id,
    UUID tenantId,
    UUID sesionId,
    UUID estudianteId,
    EstadoAsistencia estado,
    Instant registradaEn) {

  public RegistroAsistencia {
    if (id == null
        || tenantId == null
        || sesionId == null
        || estudianteId == null
        || estado == null
        || registradaEn == null) {
      throw new IllegalArgumentException("An attendance record requires all fields");
    }
  }
}
