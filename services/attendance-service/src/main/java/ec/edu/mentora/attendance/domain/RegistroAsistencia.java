package ec.edu.mentora.attendance.domain;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One explicit attendance record.
 *
 * <p>The server instant is authoritative. The device instant and offset, when present, are stored
 * only as metadata for auditing an offline capture; they never decide the effective timestamp.
 * {@code version} supports optimistic concurrency on corrections.
 */
public record RegistroAsistencia(
    UUID id,
    UUID tenantId,
    UUID sesionId,
    UUID estudianteId,
    EstadoAsistencia estado,
    Instant registradaEn,
    long version,
    @Nullable Instant dispositivoRegistradoEn,
    @Nullable Integer dispositivoOffsetMinutos) {

  @SuppressWarnings("checkstyle:ParameterNumber")
  public RegistroAsistencia(
      UUID id,
      UUID tenantId,
      UUID sesionId,
      UUID estudianteId,
      EstadoAsistencia estado,
      Instant registradaEn) {
    this(id, tenantId, sesionId, estudianteId, estado, registradaEn, 0L, null, null);
  }

  @SuppressWarnings("checkstyle:CyclomaticComplexity")
  public RegistroAsistencia {
    if (id == null
        || tenantId == null
        || sesionId == null
        || estudianteId == null
        || estado == null
        || registradaEn == null) {
      throw new IllegalArgumentException("An attendance record requires all fields");
    }
    if (version < 0) {
      throw new IllegalArgumentException("The attendance version cannot be negative");
    }
    if (dispositivoOffsetMinutos != null
        && (dispositivoOffsetMinutos < -18 * 60 || dispositivoOffsetMinutos > 18 * 60)) {
      throw new IllegalArgumentException("The device offset is out of range");
    }
  }

  /** Returns a copy with the new state and an incremented version. */
  public RegistroAsistencia corregido(EstadoAsistencia nuevoEstado) {
    if (nuevoEstado == null) {
      throw new IllegalArgumentException("The new state is required");
    }
    if (nuevoEstado == estado) {
      return this;
    }
    return new RegistroAsistencia(
        id,
        tenantId,
        sesionId,
        estudianteId,
        nuevoEstado,
        registradaEn,
        version + 1,
        dispositivoRegistradoEn,
        dispositivoOffsetMinutos);
  }
}
