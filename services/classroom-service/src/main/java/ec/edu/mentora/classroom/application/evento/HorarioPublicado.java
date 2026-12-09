package ec.edu.mentora.classroom.application.evento;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Payload of {@code HorarioPublicado}: a new version of a section schedule. */
public record HorarioPublicado(UUID paraleloId, int version, List<BloqueHorario> bloques) {

  public HorarioPublicado {
    Objects.requireNonNull(paraleloId, "paraleloId");
    Objects.requireNonNull(bloques, "bloques");
    bloques = List.copyOf(bloques);
    if (version <= 0) {
      throw new IllegalArgumentException("The schedule version must be positive");
    }
  }
}
