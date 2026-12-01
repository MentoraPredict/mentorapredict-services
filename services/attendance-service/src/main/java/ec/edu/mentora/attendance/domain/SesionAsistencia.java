package ec.edu.mentora.attendance.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record SesionAsistencia(
    UUID id,
    UUID tenantId,
    UUID aulaId,
    LocalDate fecha,
    EstadoSesion estado,
    Instant abiertaEn,
    @Nullable Instant cerradaEn) {

  public enum EstadoSesion {
    ABIERTA,
    CERRADA
  }

  public SesionAsistencia {
    if (id == null
        || tenantId == null
        || aulaId == null
        || fecha == null
        || estado == null
        || abiertaEn == null) {
      throw new IllegalArgumentException(
          "A session requires its identifiers, date and opening time");
    }
    if (estado == EstadoSesion.ABIERTA && cerradaEn != null) {
      throw new IllegalArgumentException("An open session cannot have a closing time");
    }
    if (estado == EstadoSesion.CERRADA && cerradaEn == null) {
      throw new IllegalArgumentException("A closed session requires a closing time");
    }
  }

  public SesionAsistencia cerrar(Instant instanteServidor) {
    if (estado == EstadoSesion.CERRADA) {
      return this;
    }
    return new SesionAsistencia(
        id, tenantId, aulaId, fecha, EstadoSesion.CERRADA, abiertaEn, instanteServidor);
  }
}
