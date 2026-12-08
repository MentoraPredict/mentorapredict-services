package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.evento.BloqueHorario;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** One published version of the schedule of a section. */
public record HorarioProyectado(UUID paraleloId, int version, List<BloqueHorario> bloques) {

  public HorarioProyectado {
    Objects.requireNonNull(paraleloId, "paraleloId");
    Objects.requireNonNull(bloques, "bloques");
    bloques = List.copyOf(bloques);
    if (version <= 0) {
      throw new IllegalArgumentException("The schedule version must be positive");
    }
  }
}
