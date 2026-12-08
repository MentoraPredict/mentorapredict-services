package ec.edu.mentora.classroom.application.evento;

import java.util.Objects;

/** One block of the published schedule. */
public record BloqueHorario(String dia, String inicio, String fin, String asignaturaId) {

  public BloqueHorario {
    Objects.requireNonNull(dia, "dia");
    Objects.requireNonNull(inicio, "inicio");
    Objects.requireNonNull(fin, "fin");
    Objects.requireNonNull(asignaturaId, "asignaturaId");
  }
}
