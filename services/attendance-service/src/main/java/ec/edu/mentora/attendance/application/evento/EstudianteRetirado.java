package ec.edu.mentora.attendance.application.evento;

import java.util.Objects;
import java.util.UUID;

/** Payload of {@code EstudianteRetirado}. */
public record EstudianteRetirado(
    UUID aulaId, UUID estudianteId, UUID matriculaId, long retiradoEn) {

  public EstudianteRetirado {
    Objects.requireNonNull(aulaId, "aulaId");
    Objects.requireNonNull(estudianteId, "estudianteId");
    Objects.requireNonNull(matriculaId, "matriculaId");
  }
}
