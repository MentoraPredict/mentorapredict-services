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
    validateRequiredFields(new SessionFields(id, tenantId, aulaId, fecha, estado, abiertaEn));
    validateClosingTime(estado, cerradaEn);
  }

  private static void validateRequiredFields(SessionFields fields) {
    if (fields.id() == null
        || fields.tenantId() == null
        || fields.aulaId() == null
        || fields.fecha() == null
        || fields.estado() == null
        || fields.openedAt() == null) {
      throw new IllegalArgumentException(
          "A session requires its identifiers, date and opening time");
    }
  }

  private record SessionFields(
      UUID id,
      UUID tenantId,
      UUID aulaId,
      LocalDate fecha,
      EstadoSesion estado,
      Instant openedAt) {}

  private static void validateClosingTime(EstadoSesion estado, @Nullable Instant closedAt) {
    if (estado == EstadoSesion.ABIERTA && closedAt != null) {
      throw new IllegalArgumentException("An open session cannot have a closing time");
    }
    if (estado == EstadoSesion.CERRADA && closedAt == null) {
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
