package ec.edu.mentora.classroom.application.port.in;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Command that creates a classroom. */
public record CrearAulaCommand(
    int anioLectivo,
    UUID paraleloId,
    UUID asignaturaId,
    @Nullable UUID docenteId,
    String nombre,
    String codigo) {

  public CrearAulaCommand {
    if (paraleloId == null || asignaturaId == null || nombre == null || codigo == null) {
      throw new IllegalArgumentException("The classroom command is incomplete");
    }
    if (anioLectivo < 2000 || anioLectivo > 2100) {
      throw new IllegalArgumentException("School year out of range: " + anioLectivo);
    }
  }
}
