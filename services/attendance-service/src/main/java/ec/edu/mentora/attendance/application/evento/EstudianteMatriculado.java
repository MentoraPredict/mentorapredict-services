package ec.edu.mentora.attendance.application.evento;

import java.util.Objects;
import java.util.UUID;

/** Payload of {@code EstudianteMatriculado}. */
public record EstudianteMatriculado(
    UUID aulaId, UUID estudianteId, UUID matriculaId, long matriculadoEn) {

  public EstudianteMatriculado {
    Objects.requireNonNull(aulaId, "aulaId");
    Objects.requireNonNull(estudianteId, "estudianteId");
    Objects.requireNonNull(matriculaId, "matriculaId");
  }
}
