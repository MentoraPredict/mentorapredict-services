package ec.edu.mentora.classroom.application.asistencia;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Attendance session as returned by attendance-service over the internal gRPC API. */
public record PaseDeListaRemoto(
    UUID id,
    UUID aulaId,
    LocalDate fecha,
    EstadoPaseRemoto estado,
    Instant abiertaEn,
    @Nullable Instant cerradaEn) {

  public enum EstadoPaseRemoto {
    ABIERTA,
    CERRADA
  }
}
