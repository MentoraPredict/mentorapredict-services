package ec.edu.mentora.attendance.application.evento;

import java.util.Objects;
import java.util.UUID;

/** Payload of {@code AulaCreada}; only the fields the attendance authorization needs. */
public record AulaCreada(UUID aulaId, UUID docenteId, long creadaEn) {

  public AulaCreada {
    Objects.requireNonNull(aulaId, "aulaId");
    Objects.requireNonNull(docenteId, "docenteId");
  }
}
